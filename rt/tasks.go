package rt

import (
	"context"
	"fmt"
	"os"
	"sync"
)

// task owns the structured lifetime of a launched computation. Completion of
// the body and completion of the job are separate events. No worker waits for
// a child. The last child releases a completing parent.
type task struct {
	lazy               func()
	stopStart          func() bool
	order              uint64
	manual, claimed    bool
	mu                 sync.Mutex
	dispatcher         dispatcher
	job                *job
	handle             Job
	scoped             bool
	flowScope          bool
	parent             *task
	children           map[*task]struct{}
	handlers           *NodeList
	directCompletion   bool
	handlerFailure     CompletionHandlerException
	reportUnhandled    bool
	bodyDone, complete bool
	failure            Throwable
	cancellation       Throwable
	result             any
	finish             func(outcome)
}

func reportCoroutineFailure(t Throwable) { fmt.Fprintln(os.Stderr, uncaughtText(t)) }

func newTask(parent *task, ctx context.Context, d dispatcher, handle Job, async, supervisor bool, finish func(outcome)) *task {
	return makeTask(parent, ctx, d, handle, async, supervisor, false, finish)
}

// A scoped task delivers failure to the suspending caller. It is still a
// real child: parent cancellation, children and Job.parent see the same tree.
func makeTask(parent *task, ctx context.Context, d dispatcher, handle Job, async, supervisor, scoped bool, finish func(outcome)) *task {
	j := handle.base()
	s := newScope(ctx, nil, async, supervisor)
	installCancellationHooks(s, ctx)
	t := &task{order: childOrder.Add(1), parent: parent, dispatcher: d, job: j, handle: handle, scoped: scoped, finish: finish}
	s.task = t
	j.scope = s
	j.done = make(chan struct{})
	s.ctx = overlayElements(s.ctx, nil, handle)
	t.dispatcher = bindDispatcher(d, s.ctx)
	s.ctx = context.WithValue(s.ctx, dispatcherKey{}, t.dispatcher)
	// An ordinary coroutine handles its children's failures. An
	// unattached manual Job can propagate cancellation but has no body
	// to report the uncaught exception. Report it on the failing launch.
	t.reportUnhandled = parent == nil
	if parent != nil {
		parent.mu.Lock()
		t.reportUnhandled = parent.job.scope.supervisor ||
			(parent.manual && !parent.job.scope.async && parent.reportUnhandled)
		if parent.complete {
			t.parent = nil
			s.cancel(NewJobCancellationException("Parent job is complete", nil, parent.job))
		} else {
			if parent.children == nil {
				parent.children = make(map[*task]struct{})
			}
			parent.children[t] = struct{}{}
		}
		parent.mu.Unlock()
	}
	return t
}

// beginTask handles immediate Go results as well as compiler-generated
// functions that return to the caller with a pending child frame.
func beginTask[T any](t *task, body func(context.Context, *Scope) T, immediate bool) {
	mode := CoroutineStartDefault
	if immediate {
		mode = CoroutineStartUndispatched
	}
	startTask(t, body, mode)
}

func startTask[T any](t *task, body func(context.Context, *Scope) T, mode CoroutineStart) {
	if mode == CoroutineStartLazy {
		t.setLazy(func() { startTask(t, body, CoroutineStartDefault) })
		return
	}
	start := func() {
		s := t.job.scope
		if mode != CoroutineStartAtomic && mode != CoroutineStartUndispatched && s.ctx.Err() != nil {
			t.bodyEnded(outcome{failure: cancelledBy(s.ctx)})
			return
		}
		f := newFrame(s.ctx, t.dispatcher, func(f *Frame) {
			value := body(f, s)
			f.Then(1, func() { ReturnValue(f, FrameResult(f, value)) })
		})
		f.finish = t.bodyEnded
		if mode != CoroutineStartUndispatched && interceptorOf(s.ctx) != nil {
			startFrame(f, ResultSuccess(struct{}{}), true)
		} else {
			drive(f)
		}
	}
	if mode == CoroutineStartUndispatched || interceptorOf(t.job.scope.ctx) != nil {
		start()
	} else {
		dispatchOwned(t.dispatcher, false, start, func(failure Throwable) {
			t.bodyEnded(outcome{failure: failure})
		})
	}
}

func unitBody(body func(context.Context, *Scope)) func(context.Context, *Scope) struct{} {
	return func(ctx context.Context, s *Scope) struct{} {
		body(ctx, s)
		return struct{}{}
	}
}

func (t *task) bodyEnded(r outcome) {
	if r.failure != nil {
		failure := ToThrowable(r.failure)
		if cancelledGoCall(failure, t.job.scope.ctx) {
			failure = cancelledBy(t.job.scope.ctx)
		}
		t.fail(failure)
	}
	t.mu.Lock()
	t.bodyDone = true
	t.result = r.value
	t.mu.Unlock()
	t.tryFinish()
}

// Non-cancellation failures propagate up the tree immediately, even if a
// failing child still has descendants running cleanup handlers.
func (t *task) fail(failure Throwable) {
	if isCancellation(failure) {
		t.cancel(failure)
		return
	}
	t.mu.Lock()
	if t.complete {
		t.mu.Unlock()
		return
	}
	if t.failure != nil {
		first := t.failure
		t.mu.Unlock()
		if first != failure {
			suppressOnce(first, failure)
		}
		return
	}
	t.failure = failure
	p := t.parent
	t.mu.Unlock()
	t.job.scope.cancel(failure)
	if p != nil && !t.scoped && !p.job.scope.supervisor {
		p.fail(failure)
	}
}

func (t *task) cancel(cause Throwable) {
	t.mu.Lock()
	if t.complete || t.cancellation != nil {
		t.mu.Unlock()
		return
	}
	t.cancellation = cause
	parent := t.parent
	if t.manual && !t.claimed {
		t.directCompletion = true
		defer t.endDirectCompletion()
	}
	// A lazy job with no started body and an unclaimed manual job have
	// no work to unwind. Make completion observable before cancel returns
	// when they have no outstanding children. Only one participant can
	// consume the lazy start callback.
	stop := t.stopStart
	finish := t.lazy != nil || (t.manual && !t.claimed && !t.bodyDone)
	if finish {
		t.lazy, t.stopStart = nil, nil
		t.bodyDone = true
	}
	t.mu.Unlock()
	if parent != nil && !t.scoped {
		parent.childCancelled(cause)
	}
	t.job.scope.cancel(cause)
	if stop != nil {
		stop()
	}
	if finish {
		t.tryFinish()
	}
}

func (t *task) tryFinish() {
	t.mu.Lock()
	if t.complete || !t.bodyDone || len(t.children) != 0 {
		t.mu.Unlock()
		return
	}
	t.complete = true
	s := t.job.scope
	fail := t.failure
	if fail == nil {
		fail = t.cancellation
	}
	if fail == nil && s.ctx.Err() != nil {
		fail = cancelledBy(s.ctx)
	}
	t.job.outcome = fail
	t.job.cancelled = fail != nil
	r := outcome{value: t.result, failure: fail}
	listeners, finish, p := t.handlers, t.finish, t.parent
	report := t.reportUnhandled && !t.manual && !s.async && !t.scoped && t.failure != nil
	t.handlers = nil
	t.finish = nil
	t.parent = nil
	// Publish the typed Deferred result before closing done. Never call
	// observers or dispatch resumptions while holding the task lock.
	if target, ok := t.handle.(interface{ storeResult(any) }); ok && fail == nil {
		target.storeResult(r.value)
	}
	close(t.job.done)
	t.mu.Unlock()
	s.cancel(fail)
	if p != nil {
		p.mu.Lock()
		delete(p.children, t)
		p.mu.Unlock()
	}
	if report {
		reportTaskFailure(s.ctx, fail)
	}
	// Detach the queue before calling arbitrary user completion code.
	// New listeners see a completed Job and execute immediately.
	if listeners != nil {
		for listeners.Len() != 0 {
			h := listeners.Front()
			callback := listeners.Remove(h).(func(outcome))
			h.Value = nil
			callback(r)
		}
	}
	if finish != nil {
		finish(r)
	}
	if p != nil {
		p.tryFinish()
	}
}

func (t *task) listen(fn func(outcome)) func() {
	t.mu.Lock()
	if t.complete {
		r := outcome{t.result, t.job.outcome}
		t.mu.Unlock()
		fn(r)
		return func() {}
	}
	remove := t.enqueueListener(fn)
	t.mu.Unlock()
	return remove
}

// Called with t.mu held. After tryFinish detaches the list only the
// finishing goroutine touches its elements.
func (t *task) enqueueListener(fn func(outcome)) func() {
	if t.handlers == nil {
		t.handlers = new(NodeList)
	}
	h := t.handlers.PushBack(fn)
	return func() {
		t.mu.Lock()
		if t.handlers != nil {
			t.handlers.Remove(h)
			h.Value = nil
		}
		t.mu.Unlock()
	}
}

func (j *job) listen(fn func(outcome)) func() {
	if t := j.scope.task; t != nil {
		return t.listen(fn)
	}
	// Compatibility with jobs started by Go code outside the scheduler.
	stop := make(chan struct{})
	go func() {
		select {
		case <-j.done:
			fn(outcome{failure: j.outcome})
		case <-stop:
		}
	}()
	return func() { close(stop) }
}

func (j *job) awaitFrame(f *Frame, result func() any) {
	ThrowIfCancelled(f.Context)
	w := f.pause(true)
	w.immediate = true
	if result != nil {
		w.awaited = j
	}
	detach := j.listen(func(r outcome) {
		if result == nil {
			w.resolve(nil, nil)
			return
		}
		if r.failure != nil {
			w.resolve(nil, r.failure)
			return
		}
		w.resolve(result(), nil)
	})
	w.onDispose(detach)
}

func launchTask(s *Scope, with context.Context, body func(context.Context, *Scope)) Job {
	return s.LaunchStart(with, CoroutineStartDefault, body)
}
func asyncTask[T any](s *Scope, with context.Context, body func(context.Context, *Scope) T) *Deferred[T] {
	return AsyncStart(s, with, CoroutineStartDefault, body)
}

// RunBlockingCPS drives the root and its children on the caller's event loop.
// Raw, untransformed Go callbacks keep the older blocking RunBlocking API.
func RunBlockingCPS[T any](block func(context.Context, *Scope) T) T {
	return RunBlockingOn(nil, block)
}
func RunBlockingCPSUnit(block func(context.Context, *Scope)) {
	RunBlockingCPS(unitBody(block))
}
func RunMainCPS(block func(context.Context)) {
	RunBlockingCPSUnit(func(ctx context.Context, _ *Scope) { block(ctx) })
}
func RunBlockingOn[T any](with context.Context, block func(context.Context, *Scope) T) T {
	return RunBlockingFrom(nil, with, block)
}

// The compiler supplies the enclosing frame for a direct nested builder.
// Pump the current event loop while blocked. A new Job is independent unless
// the caller explicitly supplied a parent in the builder's context.
func RunBlockingFrom[T any](caller *Frame, with context.Context, block func(context.Context, *Scope) T) T {
	var loop *eventLoop
	if caller != nil {
		loop, _ = caller.dispatcher.(*eventLoop)
	}
	if loop == nil {
		loop = newEventLoop()
	}
	var answer outcome
	finished := false
	d := dispatchFor(with, loop)
	base := context.Background()
	var parent *task
	if j := ContextGet[Job](with, JobKey); j != nil {
		base = j.base().scope.ctx
		parent = j.base().scope.task
	}
	actual := composeElements(base, with, nil, launchContext)
	if elementsOf(actual)[DispatcherKey] == nil {
		var local context.Context
		if caller != nil && caller.dispatcher == loop {
			local = elementsOf(caller.Context)[DispatcherKey]
		}
		if local == nil {
			local = &markerContext{context.WithValue(context.Background(), dispatcherKey{}, d), "BlockingEventLoop"}
		}
		actual = overlayElements(actual, local, nil)
	}
	t := makeTask(parent, actual, d, &job{}, false, false, true, func(r outcome) {
		loop.dispatch(func() { answer = r; finished = true })
	})
	beginTask(t, block, false)
	for !finished {
		loop.runOne()
	}
	if answer.failure != nil {
		panic(answer.failure)
	}
	return frameValue[T](answer.value)
}
func RunBlockingFromUnit(caller *Frame, with context.Context, block func(context.Context, *Scope)) {
	RunBlockingFrom(caller, with, unitBody(block))
}

func RunBlockingOnUnit(with context.Context, block func(context.Context, *Scope)) {
	RunBlockingOn(with, unitBody(block))
}

func nestedScope[T any](f *Frame, ctx context.Context, d dispatcher, supervisor bool, block func(context.Context, *Scope) T, transform func(outcome) outcome) {
	var parent *task
	if j := ContextGet[Job](ctx, JobKey); j != nil {
		parent = j.base().scope.task
	}
	if !sameDispatcher(f.dispatcher, d) {
		// The caller stays parked on its own dispatcher. The value is
		// checked for prompt cancellation when the caller resumes.
		w := f.pause(false)
		t := makeTask(parent, ctx, d, &job{}, false, supervisor, true, func(r outcome) {
			w.resolve(resumeAction(func() any {
				if transform != nil {
					r = transform(r)
				}
				if r.failure != nil {
					panic(r.failure)
				}
				return r.value
			}), nil)
		})
		beginTask(t, block, false)
		return
	}
	// The undispatched fast path stays on the caller's trampoline. A
	// deeply nested sequence of scopes uses frames instead of Go recursion.
	t := makeTask(parent, ctx, d, &job{}, false, supervisor, true, nil)
	child := newFrame(t.job.scope.ctx, t.dispatcher, func(body *Frame) {
		body.OnExit(func(cleanup *Frame) {
			r := body.result
			body.result = outcome{}
			w := cleanup.pause(false)
			w.immediate = true
			t.listen(func(completed outcome) { w.resolve(completed, nil) })
			t.bodyEnded(r)
			cleanup.Then(1, func() {
				completed := frameValue[outcome](cleanup.reply.value)
				if transform != nil {
					completed = transform(completed)
				}
				body.result = completed
			})
		})
		ThrowIfCancelled(body.Context)
		immediate := block(body, t.job.scope)
		body.Then(1, func() { ReturnValue(body, FrameResult(body, immediate)) })
	})
	f.setChild(child)
}

func (s *Scope) LaunchOn(ctx context.Context, block func(context.Context, *Scope)) Job {
	if s.managed() {
		return launchTask(s, ctx, block)
	}
	return s.Launch(block)
}
func AsyncOn[T any](s scoper, ctx context.Context, block func(context.Context, *Scope) T) *Deferred[T] {
	if s.scope().managed() {
		return asyncTask(s.scope(), ctx, block)
	}
	return Async(s, block)
}
func AsyncOnUnit(s scoper, ctx context.Context, block func(context.Context, *Scope)) *Deferred[struct{}] {
	return AsyncOn(s, ctx, unitBody(block))
}
