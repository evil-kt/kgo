package rt

import (
	"context"
	"sync/atomic"
	"testing"
	"time"
)

func TestCoroutineContextElements(t *testing.T) {
	var visits atomic.Int32
	pool := LimitedDispatcher(DispatchersDefault, 2)
	outer := ContextPlus(NewCoroutineName("outer"), pool)
	RunBlockingOnUnit(outer, func(ctx context.Context, s *Scope) {
		if ContextGet[*CoroutineName](ctx, NameKey).Name != "outer" {
			panic("name missing")
		}
		parent := CurrentJob(ctx)
		s.LaunchOn(NewCoroutineName("inner"), func(c context.Context, child *Scope) {
			current := CurrentJob(c)
			if ContextGet[*CoroutineName](c, NameKey).Name != "inner" || JobParent(current) != parent || parent == current {
				panic("wrong context")
			}
			visits.Add(1)
		})
		if ContextGet[*CoroutineName](s.ctx, NameKey).Name != "outer" {
			panic("context mutation")
		}
	})
	if visits.Load() != 1 {
		t.Fatal(visits.Load())
	}
	if ContextGet[*CoroutineName](ContextMinus(outer, NameKey), NameKey) != nil {
		t.Fatal("minusKey")
	}
}

func TestCompletableDeferredRace(t *testing.T) {
	const n = 100
	d := NewCompletable[int](nil)
	var wins, called atomic.Int32
	OnJobCompletion(d, func(cause Throwable) {
		if cause != nil {
			panic(cause)
		}
		called.Add(1)
	})
	dead := OnJobCompletion(d, func(Throwable) { called.Add(100) })
	dead.Dispose()
	dead.Dispose()
	ack := make(chan bool, n)
	for i := range n {
		go func() {
			if d.Complete(i) {
				wins.Add(1)
			}
			ack <- true
		}()
	}
	for range n {
		<-ack
	}
	if v := d.GetCompleted(); v < 0 || v >= n || wins.Load() != 1 || called.Load() != 1 {
		t.Fatalf("value=%d wins=%d handlers=%d", v, wins.Load(), called.Load())
	}
	OnJobCompletion(d, func(Throwable) { called.Add(1) })
	if called.Load() != 2 {
		t.Fatal("late handler did not run")
	}
}

func TestIndependentScopeCancellation(t *testing.T) {
	job := NewJob(nil, true)
	s := ScopeFor(ContextPlus(job, DispatchersDefault))
	ready := make(chan struct{})
	var cleaned atomic.Bool
	child := s.Launch(func(c context.Context, _ *Scope) {
		MachineUnit(c, func(f *Frame) {
			f.OnExit(func(*Frame) { cleaned.Store(true) })
			close(ready)
			AwaitCancellation(f)
			f.Then(1, f.End)
		})
	})
	<-ready
	job.Cancel()
	select {
	case <-job.base().done:
	case <-time.After(time.Second):
		t.Fatal("job not completed")
	}
	if !child.IsCancelled() || !child.IsCompleted() || !cleaned.Load() {
		t.Fatal("parent completed before child")
	}
}

func TestPermitsCancellation(t *testing.T) {
	for range 40 {
		sem := NewSemaphore(1, 1)
		RunBlockingCPSUnit(func(ctx context.Context, s *Scope) {
			MachineUnit(ctx, func(f *Frame) {
				j := s.Launch(func(c context.Context, _ *Scope) {
					MachineUnit(c, func(w *Frame) {
						sem.Acquire(w, nil)
						w.Then(1, func() { sem.Release(nil) })
					})
				})
				Yield(f)
				f.Then(1, func() {
					sem.Release(nil)
					j.CancelAndJoin(f)
					f.Then(2, f.End)
				})
			})
		})
		if sem.Available() != 1 {
			t.Fatal("permit lost")
		}
	}
}

func TestContinuationSyncAndAsync(t *testing.T) {
	var events []int
	v := RunBlockingCPS(func(c context.Context, s *Scope) int {
		return Machine[int](c, func(f *Frame) {
			s.Launch(func(context.Context, *Scope) { events = append(events, 2) })
			value := SuspendCoroutine(f, func(continuation Continuation[int]) { continuation.ResumeWith(ResultSuccess(42)) })
			f.Then(1, func() {
				events = append(events, 1)
				ReturnValue(f, FrameResult(f, value))
			})
		})
	})
	if v != 42 || len(events) != 2 || events[0] != 1 {
		t.Fatal(v, events)
	}
}

func TestManualJobWaitsForChildren(t *testing.T) {
	owner := NewJob(nil, false)
	deferred := NewCompletable[int](owner)
	if !Complete(owner, nil) || owner.IsCompleted() {
		t.Fatal("parent ended too early")
	}
	if !deferred.Complete(32) || !owner.IsCompleted() {
		t.Fatal("parent did not complete")
	}
}
