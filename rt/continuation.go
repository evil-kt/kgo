package rt

import (
	"context"
	"sync"
	"sync/atomic"
)

// Continuation is the public Kotlin continuation ABI. It is separate from
// Frame, which is private to the compiler's resume protocol.
type Continuation[T any] interface {
	Context() context.Context
	ResumeWith(*Result[T])
}

type callbackContinuation[T any] struct {
	context context.Context
	resume  func(*Result[T])
}

func (c *callbackContinuation[T]) Context() context.Context { return c.context }
func (c *callbackContinuation[T]) ResumeWith(r *Result[T])  { c.resume(r) }
func NewContinuation[T any](ctx context.Context, resume func(*Result[T])) Continuation[T] {
	return &callbackContinuation[T]{ctx, resume}
}

func resumeTwice() { panic(NewIllegalStateException(Ptr("Already resumed"), nil)) }

// Resume is single-shot per suspension, even if racing callbacks arrive on
// different worker threads. A callback may complete synchronously.
func SuspendCoroutine[T any](ctx context.Context, block func(Continuation[T])) T {
	if f, ok := ctx.(*Frame); ok {
		f.intercepted()
		w := f.pause(false)
		w.immediate = true
		block(NewContinuation(f.Context, func(r *Result[T]) {
			if !w.resolve(r.value, r.err) {
				resumeTwice()
			}
		}))
		var zero T
		return zero
	}
	return Machine[T](ctx, func(f *Frame) {
		x := SuspendCoroutine(f, block)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, x)) })
	})
}

// A narrowed continuation must share the reservation, cancellation
// handler, idempotence token and late-result flag with the original.
type cancellationState struct {
	context          context.Context
	wait             *suspension
	registered, late atomic.Bool
	mu               sync.Mutex
	key              any
	token            *resumeToken
}

type CancellableContinuation[T any] struct {
	*cancellationState
	original cancellableAccess
}

func (c *CancellableContinuation[T]) Context() context.Context { return c.context }
func (c *CancellableContinuation[T]) ResumeWith(r *Result[T]) {
	c.resume(outcome{value: r.value, failure: r.err}, nil)
}
func (c *CancellableContinuation[T]) IsActive() bool {
	c.wait.mu.Lock()
	defer c.wait.mu.Unlock()
	return !c.wait.ready && c.context.Err() == nil
}
func (c *CancellableContinuation[T]) IsCompleted() bool {
	c.wait.mu.Lock()
	defer c.wait.mu.Unlock()
	return c.wait.ready
}
func (c *CancellableContinuation[T]) IsCancelled() bool {
	c.wait.mu.Lock()
	defer c.wait.mu.Unlock()
	return c.wait.cancelledBeforeResume
}
func (c *CancellableContinuation[T]) Cancel(cause Throwable) bool {
	if cause != nil {
		return c.wait.cancel(cause)
	}
	synthetic := NewCancellationException(Ptr("Continuation cancelled"), nil)
	w := c.wait
	w.mu.Lock()
	finish := w.reserveNotificationLocked(outcome{failure: synthetic}, synthetic, nil, nil)
	w.mu.Unlock()
	if finish == nil {
		return false
	}
	finish()
	return true
}
func (c *CancellableContinuation[T]) InvokeOnCancellation(handler func(Throwable)) {
	if !c.registered.CompareAndSwap(false, true) {
		panic(NewIllegalStateException(Ptr("Multiple handlers for cancellation are prohibited"), nil))
	}
	c.wait.onCancelled(guardCancellationHandler(c.context, handler))
}

func SuspendCancellable[T any](ctx context.Context, block func(*CancellableContinuation[T])) T {
	if f, ok := ctx.(*Frame); ok {
		f.intercepted()
		w := f.pause(true)
		w.immediate = true
		w.observeCancellation(f.Context)
		block(&CancellableContinuation[T]{cancellationState: &cancellationState{context: f.Context, wait: w}})
		var zero T
		return zero
	}
	return Machine[T](ctx, func(f *Frame) {
		x := SuspendCancellable(f, block)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, x)) })
	})
}

func continuationFrame[T any](block func(context.Context) T, completion Continuation[T]) *Frame {
	ctx := completion.Context()
	d := contextDispatcher(ctx, &unconfinedDispatcher{})
	f := newFrame(ctx, d, func(f *Frame) {
		immediate := block(f)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, immediate)) })
	})
	f.finish = func(r outcome) { completeContinuation(completion, r) }
	return f
}
func StartCoroutine[T any](block func(context.Context) T, completion Continuation[T]) {
	f := continuationFrame(block, completion)
	_, inline := f.dispatcher.(*unconfinedDispatcher)
	startFrame(f, ResultSuccess(struct{}{}), inline)
}
func StartCoroutineUnit(block func(context.Context), completion Continuation[struct{}]) {
	StartCoroutine(func(c context.Context) struct{} { block(c); return struct{}{} }, completion)
}
func StartCoroutineOn[T, R any](block func(context.Context, R) T, receiver R, completion Continuation[T]) {
	StartCoroutine(func(c context.Context) T { return block(c, receiver) }, completion)
}
func StartCoroutineOnUnit[R any](block func(context.Context, R), receiver R, completion Continuation[struct{}]) {
	StartCoroutineUnit(func(c context.Context) { block(c, receiver) }, completion)
}

func createInitial[T any](completion Continuation[T], start func()) Continuation[struct{}] {
	var started atomic.Bool
	return NewContinuation(completion.Context(), func(r *Result[struct{}]) {
		if !started.CompareAndSwap(false, true) {
			resumeTwice()
		}
		if r.err != nil {
			completion.ResumeWith(ResultFailure[T](r.err))
			return
		}
		start()
	})
}
func CreateCoroutine[T any](block func(context.Context) T, completion Continuation[T]) Continuation[struct{}] {
	f := continuationFrame(block, completion)
	f.intercepted()
	var started atomic.Bool
	return NewContinuation(completion.Context(), func(r *Result[struct{}]) {
		if !started.CompareAndSwap(false, true) {
			resumeTwice()
		}
		_, inline := f.dispatcher.(*unconfinedDispatcher)
		startFrame(f, r, inline)
	})
}
func CreateCoroutineUnit(block func(context.Context), completion Continuation[struct{}]) Continuation[struct{}] {
	return CreateCoroutine(suspendUnit(block), completion)
}
func CreateCoroutineOn[T, R any](block func(context.Context, R) T, receiver R, completion Continuation[T]) Continuation[struct{}] {
	return CreateCoroutine(func(c context.Context) T { return block(c, receiver) }, completion)
}
func CreateCoroutineOnUnit[R any](block func(context.Context, R), receiver R, completion Continuation[struct{}]) Continuation[struct{}] {
	return CreateCoroutineUnit(func(c context.Context) { block(c, receiver) }, completion)
}

type coroutineSuspended struct{}

func (*coroutineSuspended) String() string { return "COROUTINE_SUSPENDED" }

var CoroutineSuspended any = &coroutineSuspended{}

func SuspendUnintercepted[T any](ctx context.Context, block func(Continuation[T]) any) T {
	if f, ok := ctx.(*Frame); ok {
		w := f.pause(false)
		w.raw, w.immediate = true, true
		bare := &rawContinuation[T]{frame: f, wait: w}
		result := block(bare)
		if result != CoroutineSuspended && !w.resolve(result, nil) {
			resumeTwice()
		}
		var zero T
		return zero
	}
	return Machine[T](ctx, func(f *Frame) {
		now := SuspendUnintercepted(f, block)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, now)) })
	})
}

// Raw continuations resume on the resuming thread. intercepted() returns a
// cached wrapper for the owning Kotlin frame when interception is requested.
type rawContinuation[T any] struct {
	frame   *Frame
	wait    *suspension
	once    sync.Once
	wrapped Continuation[T]
}

func (r *rawContinuation[T]) Context() context.Context { return r.frame.Context }
func (r *rawContinuation[T]) ResumeWith(result *Result[T]) {
	if !r.wait.resolve(result.value, result.err) {
		resumeTwice()
	}
}
func (r *rawContinuation[T]) Intercepted() Continuation[T] {
	r.once.Do(func() {
		if h := r.frame.intercepted(); h != nil {
			r.wrapped = NewContinuation(r.Context(), func(v *Result[T]) {
				h.resume(outcome{v.value, v.err}, func(out outcome) {
					if !r.wait.resolve(out.value, out.failure) {
						resumeTwice()
					}
				})
			})
			return
		}
		d := r.frame.dispatcher
		if _, direct := d.(*unconfinedDispatcher); direct {
			r.wrapped = r
			return
		}
		r.wrapped = NewContinuation(r.Context(), func(v *Result[T]) { d.dispatch(func() { r.ResumeWith(v) }) })
	})
	return r.wrapped
}
