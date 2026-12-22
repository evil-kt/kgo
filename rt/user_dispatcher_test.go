package rt

import (
	"context"
	"testing"
)

type countedDispatcher struct {
	ContextElementBase
	queue            testQueue
	launches, yields int
	task             Job
}

func (d *countedDispatcher) Dispatch(ctx context.Context, r Runnable) {
	d.task = ContextGet[Job](ctx, JobKey)
	d.launches++
	d.queue.dispatch(r.Run)
}
func (d *countedDispatcher) DispatchYield(_ context.Context, r Runnable) {
	d.yields++
	d.queue.dispatch(r.Run)
}

func TestCustomDispatcherResumption(t *testing.T) {
	d := &countedDispatcher{ContextElementBase: NewContextElement(DispatcherKey), queue: make(testQueue, 8)}
	parent := NewJob(nil, false)
	scope := ScopeFor(ContextPlus(parent, d))
	child := scope.Launch(func(ctx context.Context, _ *Scope) {
		MachineUnit(ctx, func(f *Frame) {
			Yield(f)
			f.Then(1, f.End)
		})
	})
	if child.IsCompleted() || d.task != child || d.launches != 1 {
		t.Fatal("initial dispatch did not receive the child job")
	}
	d.queue.advance(t)
	if child.IsCompleted() || d.yields != 1 {
		t.Fatal("yield was not dispatched")
	}
	d.queue.advance(t)
	if !child.IsCompleted() || d.launches != 1 || d.yields != 1 || child.IsCancelled() {
		t.Fatal("invalid job completion")
	}
	Complete(parent, nil)
}

func TestLimitedDispatcherUsesDelegate(t *testing.T) {
	d := &countedDispatcher{ContextElementBase: NewContextElement(DispatcherKey), queue: make(testQueue, 103)}
	limit := LimitedDispatcher(d, 2)
	schedule := dispatchFor(limit, nil)
	count := 0
	for range 100 {
		schedule.dispatch(func() { count++ })
	}
	if len(d.queue) != 2 || count != 0 {
		t.Fatal("limited view bypassed delegate or exceeded its limit")
	}
	for len(d.queue) != 0 {
		d.queue.advance(t)
	}
	if count != 100 {
		t.Fatal(count)
	}
	schedule.dispatch(func() { count++ })
	d.queue.advance(t)
	if count != 101 {
		t.Fatal("a completed lane was retained")
	}
}

func TestScopeFailureReturnsThroughCaller(t *testing.T) {
	var root Job
	var completed bool
	boom := NewIllegalStateException(Ptr("nested"), nil)
	RunBlockingCPSUnit(func(ctx context.Context, _ *Scope) {
		MachineUnit(ctx, func(f *Frame) {
			root = CurrentJob(f.Context)
			f.OnExit(func(_ *Frame) {
				if r := f.TakeFailure(); r != boom || !root.IsActive() {
					t.Fatalf("failure escaped child boundary: %v", r)
				}
				for range JobChildren(root) {
					t.Fatal("scope resumed before leaving the job tree")
				}
				completed = true
			})
			CoroutineScopeUnit(f, func(inner context.Context, _ *Scope) {
				if JobParent(CurrentJob(inner)) != root {
					t.Fatal("scope not registered")
				}
				panic(boom)
			})
			f.Then(1, f.End)
		})
	})
	if !completed || !root.IsCompleted() || root.IsCancelled() {
		t.Fatal("parent state")
	}
}
