package rt

import (
	"context"
	"sync"
)

// startCoroutineUninterceptedOrReturn enters on the caller's thread. A
// synchronous result (or throw) belongs only to that caller. Once execution
// actually suspends, the supplied completion owns the eventual result.
func StartUnintercepted[T any](block func(context.Context) T, completion Continuation[T]) any {
	ctx := completion.Context()
	f := newFrame(ctx, contextDispatcher(ctx, &unconfinedDispatcher{}), func(f *Frame) {
		immediate := block(f)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, immediate)) })
	})
	var decision sync.Mutex
	var immediate *outcome
	returned := false
	f.finish = func(r outcome) {
		decision.Lock()
		if !returned {
			immediate = &r
			decision.Unlock()
			return
		}
		decision.Unlock()
		completeContinuation(completion, r)
	}
	drive(f)
	decision.Lock()
	returned = true
	result := immediate
	decision.Unlock()
	if result == nil {
		return CoroutineSuspended
	}
	if result.failure != nil {
		panic(result.failure)
	}
	return result.value
}
func completeContinuation[T any](completion Continuation[T], r outcome) {
	if r.failure != nil {
		completion.ResumeWith(ResultFailure[T](ToThrowable(r.failure)))
		return
	}
	completion.ResumeWith(ResultSuccess(frameValue[T](r.value)))
}
func suspendUnit(block func(context.Context)) func(context.Context) struct{} {
	return func(c context.Context) struct{} { block(c); return struct{}{} }
}
func StartUninterceptedUnit(block func(context.Context), completion Continuation[struct{}]) any {
	return StartUnintercepted(suspendUnit(block), completion)
}
func StartUninterceptedOn[T, R any](block func(context.Context, R) T, receiver R, completion Continuation[T]) any {
	return StartUnintercepted(func(ctx context.Context) T { return block(ctx, receiver) }, completion)
}
func StartUninterceptedOnUnit[R any](block func(context.Context, R), receiver R, completion Continuation[struct{}]) any {
	return StartUninterceptedUnit(func(ctx context.Context) { block(ctx, receiver) }, completion)
}

// Initial continuations retain the original context but defer the choice of
// entry dispatcher until intercepted() is requested.
type initialContinuation struct {
	Continuation[struct{}]
	frame       *Frame
	once        sync.Once
	intercepted Continuation[struct{}]
}

func (c *initialContinuation) Intercepted() Continuation[struct{}] {
	c.once.Do(func() {
		if h := c.frame.intercepted(); h != nil {
			c.frame.transferHook = true
			c.intercepted = NewContinuation(c.Context(), func(v *Result[struct{}]) {
				h.resume(outcome{v.value, v.err}, func(r outcome) {
					completeContinuation[struct{}](c.Continuation, r)
				})
			})
			return
		}
		d := contextDispatcher(c.Context(), &unconfinedDispatcher{})
		if _, ok := d.(*unconfinedDispatcher); ok {
			c.intercepted = c
			return
		}
		c.intercepted = NewContinuation(c.Context(), func(r *Result[struct{}]) { d.dispatch(func() { c.ResumeWith(r) }) })
	})
	return c.intercepted
}
func Intercepted[T any](c Continuation[T]) Continuation[T] {
	if i, ok := c.(interface{ Intercepted() Continuation[T] }); ok {
		return i.Intercepted()
	}
	return c
}
func CreateUnintercepted[T any](block func(context.Context) T, completion Continuation[T]) Continuation[struct{}] {
	f := continuationFrame(block, completion)
	initial := createInitial(completion, func() { drive(f) })
	return &initialContinuation{Continuation: initial, frame: f}
}
func CreateUninterceptedUnit(block func(context.Context), c Continuation[struct{}]) Continuation[struct{}] {
	return CreateUnintercepted(suspendUnit(block), c)
}
func CreateUninterceptedOn[T, R any](block func(context.Context, R) T, receiver R, c Continuation[T]) Continuation[struct{}] {
	return CreateUnintercepted(func(ctx context.Context) T { return block(ctx, receiver) }, c)
}
func CreateUninterceptedOnUnit[R any](block func(context.Context, R), receiver R, c Continuation[struct{}]) Continuation[struct{}] {
	return CreateUninterceptedUnit(func(ctx context.Context) { block(ctx, receiver) }, c)
}
