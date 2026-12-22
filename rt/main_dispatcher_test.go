package rt

import (
	"context"
	"slices"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

type manualMain struct {
	queue  testQueue
	active atomic.Bool
}

func (m *manualMain) Post(task func()) {
	m.queue.dispatch(func() {
		m.active.Store(true)
		defer m.active.Store(false)
		task()
	})
}
func (m *manualMain) IsCurrent() bool { return m.active.Load() }

func TestMainRegistrationAndImmediate(t *testing.T) {
	original := MainDispatcher()
	first := &manualMain{queue: make(testQueue, 8)}
	second := &manualMain{queue: make(testQueue, 8)}
	a := InstallMainDispatcher(first)
	defer a.Dispose()
	host := MainDispatcher()
	b := InstallMainDispatcher(second)
	defer b.Dispose()
	if host == MainDispatcher() {
		t.Fatal("new host not selected")
	}
	b.Dispose()
	if host != MainDispatcher() {
		t.Fatal("previous host was not restored")
	}
	immediate := ImmediateDispatcher(host)
	if host == immediate || ImmediateDispatcher(immediate) != immediate {
		t.Fatal("invalid immediate binding")
	}
	scope := MainScope()
	defer scope.Cancel()
	var seen []string
	j := scope.Launch(func(c context.Context, s *Scope) {
		seen = append(seen, "start")
		s.LaunchOn(immediate, func(context.Context, *Scope) {
			if !first.IsCurrent() {
				t.Error("immediate on wrong worker")
			}
			seen = append(seen, "inline")
		})
		seen = append(seen, "parent")
		MachineUnit(c, func(f *Frame) {
			Yield(f)
			f.Then(1, func() { seen = append(seen, "resume"); f.End() })
		})
	})
	if l := len(first.queue); l != 1 || len(seen) != 0 {
		t.Fatal(l, seen)
	}
	first.queue.advance(t)
	if j.IsCompleted() || !slices.Equal(seen, []string{"start", "inline", "parent"}) {
		t.Fatal(seen)
	}
	a.Dispose()
	if MainDispatcher() != original {
		t.Fatal("binding persisted")
	}
	// Existing work keeps the loop selected when the scope was created.
	first.queue.advance(t)
	if !j.IsCompleted() || j.IsCancelled() || !slices.Equal(seen, []string{"start", "inline", "parent", "resume"}) {
		t.Fatal(seen)
	}
}

type rejectingQueue struct {
	ContextElementBase
	queue  testQueue
	reject Throwable
}

func (r *rejectingQueue) Dispatch(_ context.Context, task Runnable) {
	r.queue.dispatch(task.Run)
	if r.reject != nil {
		panic(r.reject)
	}
}

func TestDispatcherRejectionIsSingleShot(t *testing.T) {
	parent := NewJob(nil, true)
	defer parent.Cancel()
	source := ScopeFor(parent)
	failure := NewIllegalStateException(Ptr("rejected"), nil)
	d := &rejectingQueue{ContextElementBase: NewContextElement(DispatcherKey), queue: make(testQueue, 8), reject: failure}
	var ran atomic.Int32
	never := AsyncOn(source, d, func(context.Context, *Scope) int { ran.Add(1); return 123 })
	if !never.IsCompleted() || never.GetCompletionExceptionOrNull() != failure {
		t.Fatal("startup rejection orphaned a job")
	}
	d.queue.advance(t)
	if ran.Load() != 0 {
		t.Fatal("late work after rejection")
	}
	d.reject = nil
	child := AsyncOn(source, d, func(c context.Context, _ *Scope) int {
		return Machine[int](c, func(f *Frame) {
			f.OnExit(func(*Frame) { ran.Add(1) })
			Yield(f)
			f.Then(1, func() { ran.Add(10); ReturnValue(f, 42) })
		})
	})
	d.reject = failure
	d.queue.advance(t)
	select {
	case <-child.done:
	case <-time.After(5 * time.Second):
		t.Fatal("resume rejection orphaned a job")
	}
	d.queue.advance(t)
	if ran.Load() != 1 || child.GetCompletionExceptionOrNull() != failure {
		t.Fatal("wrong cleanup or failure", ran.Load(), child.GetCompletionExceptionOrNull())
	}
	if !parent.IsActive() {
		t.Fatal("supervisor cancelled by rejection")
	}
}

func TestCloseableWorkerLimitAndDrain(t *testing.T) {
	ctx := NewFixedDispatcher(2, "workers")
	defer ctx.Close()
	pool := ctx.(*threadPoolDispatcher)
	var running, peak atomic.Int32
	var finished sync.WaitGroup
	entered := make(chan struct{}, 32)
	release := make(chan struct{})
	for range 32 {
		finished.Add(1)
		pool.Dispatch(context.Background(), RunnableFunc(func() {
			defer finished.Done()
			now := running.Add(1)
			for prev := peak.Load(); prev < now; prev = peak.Load() {
				if peak.CompareAndSwap(prev, now) {
					break
				}
			}
			entered <- struct{}{}
			<-release
			running.Add(-1)
		}))
	}
	for range 2 {
		select {
		case <-entered:
		case <-time.After(5 * time.Second):
			close(release)
			t.Fatal("workers failed to start")
		}
	}
	ctx.Close()
	close(release)
	finished.Wait()
	if peak.Load() != 2 {
		t.Fatal("wrong parallelism", peak.Load())
	}
	job := NewJob(nil, false)
	cleanup := make(chan struct{})
	pool.Dispatch(job, RunnableFunc(func() { close(cleanup) }))
	select {
	case <-cleanup:
	case <-time.After(5 * time.Second):
		t.Fatal("late continuation was dropped")
	}
	if !job.IsCancelled() {
		t.Fatal("late submission did not cancel job")
	}
}
