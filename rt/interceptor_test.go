package rt

import (
	"context"
	"slices"
	"testing"
)

type interceptorRecorder struct {
	ContextElementBase
	check     func()
	callbacks []string
}

func (d *interceptorRecorder) KotlinIntercept(c Continuation[any]) Continuation[any] {
	d.check()
	d.callbacks = append(d.callbacks, "intercept")
	return NewContinuation(c.Context(), func(r *Result[any]) {
		d.check()
		d.callbacks = append(d.callbacks, "resume")
		c.ResumeWith(r)
	})
}
func (d *interceptorRecorder) ReleaseInterceptedContinuation(c Continuation[any]) {
	d.check()
	d.callbacks = append(d.callbacks, "release")
}

func TestInterceptorRunsOutsideChannelLocks(t *testing.T) {
	ch := NewCoroutineChannel[int](0, BufferOverflowSuspend, nil)
	d := &interceptorRecorder{ContextElementBase: NewContextElement(DispatcherKey)}
	d.check = func() {
		if !ch.mu.TryLock() {
			t.Fatal("user code ran while the channel was locked")
		}
		ch.mu.Unlock()
	}
	q := make(testQueue, 4)
	var result outcome
	parkedRead(d, q, ch, func(r outcome) { result = r })
	if !ch.TrySend(5).IsSuccess() || result.value != 5 || len(q) != 0 {
		t.Fatal(result)
	}
	if !slices.Equal(d.callbacks, []string{"intercept", "resume", "release"}) {
		t.Fatal(d.callbacks)
	}
}

func TestInterceptedContinuationSuspendsTwice(t *testing.T) {
	d := &interceptorRecorder{ContextElementBase: NewContextElement(DispatcherKey), check: func() {}}
	var pending Continuation[int]
	var total int
	StartCoroutine(func(ctx context.Context) int {
		return Machine[int](ctx, func(f *Frame) {
			box := func(c Continuation[int]) { pending = c }
			one := SuspendCoroutine(f, box)
			f.Then(1, func() {
				first := FrameResult(f, one)
				two := SuspendCoroutine(f, box)
				f.Then(2, func() { ReturnValue(f, first+FrameResult(f, two)) })
			})
		})
	}, NewContinuation(d, func(r *Result[int]) { total = r.Value() }))
	pending.ResumeWith(ResultSuccess(10))
	pending.ResumeWith(ResultSuccess(32))
	expected := []string{"intercept", "resume", "resume", "resume", "release"}
	if total != 42 || !slices.Equal(d.callbacks, expected) {
		t.Fatal(total, d.callbacks)
	}
}
