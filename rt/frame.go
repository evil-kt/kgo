// The mixed compiler lowers a suspend function to a chain of states.
// Each continuation carries a label and a typed Go closure. The closure is
// the spill area. A suspended call has no Go activation on the stack.
package rt

import (
	"context"
	"fmt"
	"sync"
)

type resumeAction func() any

type outcome struct {
	value   any
	failure any
}

// Frame is a single invocation, owned by one dispatcher at a time. It also
// implements context.Context so exported Go signatures need not change.
// Pass a Frame only as the context argument of a lowered suspension point.
// Store its embedded Context in user-visible values and new jobs.
type Frame struct {
	context.Context
	plan         *threadPlan
	hook         *interception
	transferHook bool
	dispatcher   dispatcher
	parent       *Frame
	finish       func(outcome)
	label        int
	step         func()
	child        *Frame
	wait         *suspension
	defers       []func(*Frame)
	returning    bool
	reply        outcome
	result       outcome
}

func (f *Frame) Label() int { return f.label }

// Then installs a resume state. The current state must return immediately.
func (f *Frame) Then(label int, next func()) {
	if f.step != nil || f.returning || next == nil {
		panic("invalid coroutine transition")
	}
	f.label, f.step = label, next
}

// End finishes a Unit frame, or a block used for a catch/finally region.
func (f *Frame) End() { f.returning = true }

// ReturnValue converts literals at their declared result type, before boxing.
func ReturnValue[T any](f *Frame, value T) {
	f.result.value = value
	f.returning = true
}

func frameValue[T any](value any) T {
	if value == nil {
		var zero T
		return zero
	}
	return value.(T)
}

// FrameResult is typed by the synchronous result of the call. A pending
// invocation replaces it with the delivered result. Failure is propagated by
// the trampoline before any code in the resume state can run.
func FrameResult[T any](f *Frame, immediate T) T {
	if f.reply.value == nil {
		return immediate
	}
	return frameValue[T](f.reply.value)
}

func (f *Frame) OnExit(block func(*Frame)) {
	f.defers = append(f.defers, block)
}

// TakeFailure is used only inside lowered deferred handlers. A handler has
// its own frame and may suspend. Sibling handlers see any replacement failure.
func (f *Frame) TakeFailure() any {
	failure := f.result.failure
	f.result.failure = nil
	return failure
}

func (f *Frame) abort(v any) {
	f.result = outcome{failure: v}
	f.returning = true
	f.child = nil
	if w := f.wait; w != nil {
		// The registration callback threw before it returned control.
		// Release external hooks even though this waiter will never arm.
		w.mu.Lock()
		w.frame = nil
		w.delivered = true
		w.onCancel = nil
		finish := w.reserveLocked(outcome{failure: v}, nil, nil)
		w.mu.Unlock()
		if finish != nil {
			finish()
		}
	}
	f.wait = nil
	f.step = nil
}

func (f *Frame) invoke(step func()) {
	defer func() {
		if v := recover(); v != nil {
			f.abort(v)
		}
	}()
	step()
}

func newFrame(ctx context.Context, d dispatcher, start func(*Frame)) *Frame {
	f := &Frame{Context: ctx, dispatcher: d, plan: activePlan(ctx)}
	f.step = func() { start(f) }
	return f
}

func (f *Frame) setChild(child *Frame) {
	if f.child != nil || f.wait != nil {
		panic("two calls without a coroutine transition")
	}
	if f.transferHook {
		child.hook, f.hook = f.hook, nil
		f.transferHook = false
	}
	child.parent = f
	f.child = child
}

// drive is a trampoline for nested calls, returns, loop back edges and
// exception unwinding. It never waits for external work on a worker thread.
func drive(f *Frame) { executeFrames(f, nil, outcome{}) }
func executeFrames(f *Frame, pending *suspension, reply outcome) {
	var bindings threadBindings
	defer bindings.clear()
	if pending != nil {
		f.traceState("resumed")
		bindings.enter(f)
		pending.deliver(f, reply)
	}
	// A state transition is not a suspension. Keep executing immediate
	// calls, returns and loop back edges on the same dispatcher turn.
	// Only a real wait, yield or dispatcher change transfers execution.
	for {
		if f.plan != nil {
			bindings.enter(f)
		}
		if f.returning {
			if i := len(f.defers) - 1; i >= 0 {
				next := f.defers[i]
				f.defers[i] = nil
				f.defers = f.defers[:i]
				nested := newFrame(f.Context, f.dispatcher, next)
				nested.parent = f
				f = nested
				continue
			}
			if h := f.hook; h != nil {
				f.hook = nil
				f.invoke(h.release)
			}
			if f.plan != nil {
				bindings.leave(f)
			}
			r, p := f.result, f.parent
			if p == nil {
				f.finish(r)
				return
			}
			f = p
			if r.failure != nil {
				f.abort(r.failure)
			} else if !f.returning {
				f.reply = r
			}
			continue
		}
		if f.step == nil {
			f.returning = true
			continue
		}
		step := f.step
		f.step = nil
		f.invoke(step)
		f.reply = outcome{}
		if f.child != nil {
			child := f.child
			f.child = nil
			f = child
			continue
		}
		if w := f.wait; w != nil {
			// Channel and mutex operations reserve waiters while holding
			// internal locks. Run the user's interceptor only after the
			// registration step has returned and those locks are free.
			if !w.raw {
				f.invoke(func() { w.hook = f.intercepted() })
				if f.wait == nil {
					continue
				}
			}
			f.wait = nil
			// Nothing may touch f after a callback can schedule it.
			if w.arm(f, &bindings) {
				continue
			}
			return
		}
	}
}

// Machine returns synchronously at a Go boundary, or transfers to the
// caller's trampoline at a Kotlin call site. There is no stackful "yield".
func Machine[T any](ctx context.Context, start func(*Frame)) T {
	if parent, ok := ctx.(*Frame); ok {
		parent.setChild(newFrame(parent.Context, parent.dispatcher, start))
		var zero T
		return zero
	}
	loop := newEventLoop()
	var answer outcome
	done := false
	f := newFrame(ctx, loop, start)
	f.finish = func(r outcome) { answer = r; done = true }
	drive(f)
	for !done {
		loop.runOne()
	}
	if answer.failure != nil {
		panic(answer.failure)
	}
	return frameValue[T](answer.value)
}
func MachineUnit(ctx context.Context, start func(*Frame)) {
	Machine[struct{}](ctx, start)
}

// A suspension's one-shot handshake also handles completion before the
// function that registered a callback has returned. A cancel hook is detached
// on every exit, so completed delays do not retain their parent jobs.
type suspension struct {
	awaited     *job
	direct      bool
	raw         bool
	hook        *interception
	unit        bool
	observing   bool
	yield       bool
	selection   uint64 // immutable before publishing a multi-clause waiter
	immediate   bool
	undelivered func()
	settled     bool
	delivered   bool
	mu          sync.Mutex
	frame       *Frame
	ready       bool
	armed       bool
	result      outcome
	dispose     []func()
	onCancel    []func(Throwable)
	prompt      bool
	cancelled   Throwable
	// A successful resume can be discarded when dispatch loses to
	// cancellation. Its continuation is completed, not itself cancelled.
	cancelledBeforeResume bool
}

func (f *Frame) pause(cancellable bool) *suspension {
	if f.child != nil || f.wait != nil {
		panic("missing coroutine transition")
	}
	w := &suspension{frame: f, prompt: cancellable}
	f.wait = w
	return w
}

func (w *suspension) onDispose(fn func()) {
	w.mu.Lock()
	if w.ready {
		w.mu.Unlock()
		fn()
		return
	}
	w.dispose = append(w.dispose, fn)
	w.mu.Unlock()
}
func (w *suspension) onCancelled(fn func(Throwable)) {
	w.mu.Lock()
	t := w.cancelled
	if t == nil && !w.delivered && (!w.ready || w.prompt && w.result.failure == nil) {
		w.onCancel = append(w.onCancel, fn)
	}
	w.mu.Unlock()
	if t != nil {
		fn(t)
	}
}
func (w *suspension) cancel(t Throwable) bool { return w.complete(outcome{failure: t}, t) }
func (w *suspension) resolve(value any, failure any) bool {
	return w.complete(outcome{value, failure}, nil)
}

// reserve linearizes acquisition of a pending continuation with cancellation.
// Channel queues call it while holding their mutex. The returned function
// must be run once *after* unlocking, since disposal can enter the same queue
// and a dispatched coroutine can run user code immediately.
func (w *suspension) reserve(result outcome, cancelled Throwable, undelivered func()) func() {
	w.mu.Lock()
	defer w.mu.Unlock()
	return w.reserveLocked(result, cancelled, undelivered)
}

func (w *suspension) reserveLocked(result outcome, cancelled Throwable, undelivered func()) func() {
	return w.reserveNotificationLocked(result, cancelled, undelivered, cancelled)
}

// Explicit CancellableContinuation.cancel(null) has two observations:
// already-registered handlers see null, while awaiting code and handlers
// registered afterwards see the materialized cancellation exception.
func (w *suspension) reserveNotificationLocked(result outcome, cancelled Throwable, undelivered func(), notify Throwable) func() {
	if w.ready {
		return nil
	}
	w.ready, w.result, w.cancelled = true, result, cancelled
	w.cancelledBeforeResume = cancelled != nil
	if undelivered != nil {
		w.undelivered = undelivered
	}
	dispose := w.dispose
	w.dispose = nil
	var handlers []func(Throwable)
	if cancelled != nil || result.failure != nil || !w.prompt {
		handlers = w.onCancel
		w.onCancel = nil
	}
	return func() {
		for _, fn := range dispose {
			fn()
		}
		if cancelled != nil {
			for _, fn := range handlers {
				callCancellationHandler(fn, notify)
			}
		}
		w.mu.Lock()
		w.settled = true
		w.mu.Unlock()
		w.publish()
	}
}
func (w *suspension) complete(result outcome, cancelled Throwable) bool {
	finish := w.reserve(result, cancelled, nil)
	if finish == nil {
		return false
	}
	finish()
	return true
}

func callCancellationHandler(fn func(Throwable), t Throwable) {
	defer func() {
		if r := recover(); r != nil {
			reportCoroutineFailure(ToThrowable(r))
		}
	}()
	fn(t)
}

// Only the owning frame calls observeCancellation. Callback-based
// suspensions need the hook even while their registration block is running.
func (w *suspension) observeCancellation(ctx context.Context) {
	if w.prompt && !w.observing && ctx.Done() != nil {
		w.observing = true
		stop := onContextCancelled(ctx, func() {
			// A child may cancel its parent before the child's completion
			// listener runs. await must surface the child's own exception,
			// even while the parent is already cancelling.
			if w.awaited != nil {
				if cause := w.awaited.awaitFailure(); cause != nil {
					w.cancel(cause)
					return
				}
			}
			w.cancel(cancelledBy(ctx))
		})
		w.onDispose(func() { stop() })
	}
}
func (w *suspension) arm(f *Frame, bindings *threadBindings) bool {
	w.observeCancellation(f.Context)
	w.mu.Lock()
	if w.immediate && w.settled {
		r := w.result
		w.frame = nil
		w.result = outcome{}
		w.mu.Unlock()
		w.deliver(f, r)
		return true
	}
	// The resume callback may run immediately, even on this goroutine.
	// Release context state before publishing a parked continuation,
	// and never call user code while holding the handshake lock.
	if len(*bindings) != 0 {
		w.mu.Unlock()
		bindings.clear()
		w.mu.Lock()
	}
	f.traceState("suspended")
	w.armed = true
	w.mu.Unlock()
	w.publish()
	return false
}
func (w *suspension) publish() {
	w.mu.Lock()
	if !w.settled || !w.armed || w.frame == nil {
		w.mu.Unlock()
		return
	}
	f := w.frame
	w.frame = nil
	reply := w.result
	direct := w.direct
	w.result = outcome{}
	w.mu.Unlock()
	if direct {
		executeFrames(f, w, reply)
		return
	}
	if h := w.hook; h != nil {
		if w.unit && reply.failure == nil {
			reply.value = struct{}{}
		}
		h.resume(reply, func(r outcome) { executeFrames(f, w, r) })
		return
	}
	run := func() { executeFrames(f, w, reply) }
	if w.raw {
		run()
		return
	}
	dispatchOwned(f.dispatcher, w.yield, run, func(failure Throwable) {
		f.dispatcher = ioPool
		ioPool.dispatch(func() {
			// Reservation already won. If dispatch rejected a retained
			// value, release it once and notify the cancellation handlers.
			if reply.failure == nil {
				w.mu.Lock()
				w.cancelled = failure
				handlers, lost := w.onCancel, w.undelivered
				w.onCancel, w.undelivered = nil, nil
				w.mu.Unlock()
				if lost != nil {
					callCancellationHandler(func(Throwable) { lost() }, failure)
				}
				for _, fn := range handlers {
					callCancellationHandler(fn, failure)
				}
				reply = outcome{failure: failure}
			}
			executeFrames(f, w, reply)
		})
	})
}

func (w *suspension) deliver(f *Frame, reply outcome) {
	w.mu.Lock()
	w.delivered = true
	var t Throwable
	if w.prompt && reply.failure == nil && f.Context.Err() != nil {
		t = cancelledBy(f.Context)
		w.cancelled = t
		reply.failure = t
	}
	handlers, undelivered := w.onCancel, w.undelivered
	w.onCancel, w.undelivered = nil, nil
	w.mu.Unlock()
	if t != nil {
		if undelivered != nil {
			callCancellationHandler(func(Throwable) { undelivered() }, t)
		}
		for _, fn := range handlers {
			callCancellationHandler(fn, t)
		}
	}
	if reply.failure != nil {
		f.abort(reply.failure)
		return
	}
	// Deferred receive transforms and interceptors can throw Kotlin exceptions.
	// Route those through the receiving frame's own catch/finally chain.
	if action, ok := reply.value.(resumeAction); ok {
		f.invoke(func() { f.reply = outcome{value: action()} })
	} else {
		f.reply = reply
	}
}

func (f *Frame) String() string { return fmt.Sprintf("CoroutineFrame(label=%d)", f.label) }
