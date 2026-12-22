package rt

import (
	"context"
	"sync"
)

// Kotlin's interceptor method is polymorphic. The compiler emits one
// interface entry for Continuation<Any?> alongside the typed Kotlin body.
type continuationInterceptor interface {
	KotlinIntercept(Continuation[any]) Continuation[any]
}
type interceptorRelease interface {
	ReleaseInterceptedContinuation(Continuation[any])
}

// The wrapper belongs to the Kotlin continuation, rather than to an
// individual timer, channel operation or callback. It may be invoked from
// another goroutine. The pending target is consumed before entering user code.
type interception struct {
	mu           sync.Mutex
	owner        continuationInterceptor
	raw, wrapped Continuation[any]
	next         func(outcome)
	released     bool
}

func interceptorOf(ctx context.Context) continuationInterceptor {
	c, _ := elementsOf(ctx)[DispatcherKey].(continuationInterceptor)
	return c
}
func newInterception(owner continuationInterceptor, ctx context.Context) *interception {
	h := &interception{owner: owner}
	h.raw = NewContinuation(ctx, func(r *Result[any]) {
		h.mu.Lock()
		next := h.next
		h.next = nil
		h.mu.Unlock()
		if next == nil {
			resumeTwice()
		}
		next(outcome{r.value, r.err})
	})
	h.wrapped = owner.KotlinIntercept(h.raw)
	return h
}
func (h *interception) resume(r outcome, next func(outcome)) {
	h.mu.Lock()
	if h.released || h.next != nil {
		h.mu.Unlock()
		resumeTwice()
	}
	h.next = next
	h.mu.Unlock()
	result := ResultSuccess[any](r.value)
	if r.failure != nil {
		result.err = ToThrowable(r.failure)
	}
	h.wrapped.ResumeWith(result)
}
func (h *interception) release() {
	h.mu.Lock()
	if h.released {
		h.mu.Unlock()
		return
	}
	h.released = true
	h.next = nil
	h.mu.Unlock()
	if r, ok := h.owner.(interceptorRelease); ok && !SameReference(h.raw, h.wrapped) {
		r.ReleaseInterceptedContinuation(h.wrapped)
	}
}
func (f *Frame) intercepted() *interception {
	if f.hook == nil {
		if custom := interceptorOf(f.Context); custom != nil {
			f.hook = newInterception(custom, f.Context)
		}
	}
	return f.hook
}

func startFrame(f *Frame, initial *Result[struct{}], inline bool) {
	enter := func(r outcome) {
		if r.failure != nil {
			f.abort(r.failure)
		}
		drive(f)
	}
	r := outcome{initial.value, initial.err}
	if h := f.intercepted(); h != nil {
		f.transferHook = true
		h.resume(r, enter)
	} else if inline {
		enter(r)
	} else {
		dispatchOwned(f.dispatcher, false, func() { enter(r) }, func(failure Throwable) {
			f.dispatcher = ioPool
			ioPool.dispatch(func() { enter(outcome{failure: failure}) })
		})
	}
}

// Manual calls of interceptContinuation adapt the typed Go continuation
// at the erased boundary. Return the input unchanged for an identity wrapper.
type interceptedContinuation[T any] struct {
	Continuation[T]
	wrapped Continuation[any]
}

func (c *interceptedContinuation[T]) erasedContinuation() Continuation[any] { return c.wrapped }
func (c *interceptedContinuation[T]) ResumeWith(r *Result[T]) {
	c.wrapped.ResumeWith(&Result[any]{value: r.value, err: r.err})
}
func customIntercept[T any](element continuationInterceptor, c Continuation[T]) Continuation[T] {
	raw := NewContinuation(c.Context(), func(r *Result[any]) {
		if r.err != nil {
			c.ResumeWith(ResultFailure[T](r.err))
			return
		}
		c.ResumeWith(ResultSuccess(frameValue[T](r.value)))
	})
	wrapped := element.KotlinIntercept(raw)
	if SameReference(wrapped, raw) {
		return c
	}
	return &interceptedContinuation[T]{c, wrapped}
}

func ReleaseContinuation(element context.Context, continuation any) {
	releaser, ok := element.(interceptorRelease)
	if !ok {
		return
	}
	if original, ok := unprojected(continuation).(interface{ erasedContinuation() Continuation[any] }); ok {
		releaser.ReleaseInterceptedContinuation(original.erasedContinuation())
	} else if value, ok := continuation.(Continuation[any]); ok {
		releaser.ReleaseInterceptedContinuation(value)
	}
}
