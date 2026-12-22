package rt

import (
	"context"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

func TestRejectedReservationReleasesResource(t *testing.T) {
	parent := NewJob(nil, true)
	defer parent.Cancel()
	scope := ScopeFor(parent)
	queue := &rejectingQueue{ContextElementBase: NewContextElement(DispatcherKey), queue: make(testQueue, 10)}
	var saved *CancellableContinuation[int]
	var releases, handlers atomic.Int32
	pending := AsyncOn(scope, queue, func(ctx context.Context, _ *Scope) int {
		return SuspendCancellable(ctx, func(c *CancellableContinuation[int]) {
			saved = c
			c.InvokeOnCancellation(func(Throwable) { handlers.Add(1) })
		})
	})
	queue.queue.advance(t)
	queue.reject = NewIllegalStateException(Ptr("queue stopped"), nil)
	saved.Resume(7, func(Throwable) { releases.Add(1) })
	select {
	case <-pending.done:
	case <-time.After(4 * time.Second):
		t.Fatal("rejection did not finish the deferred")
	}
	queue.queue.advance(t)
	if releases.Load() != 1 || handlers.Load() != 1 || pending.GetCompletionExceptionOrNull() != queue.reject {
		t.Fatal("lost or doubled cleanup", releases.Load(), handlers.Load())
	}
}

func TestRejectedLimitedDispatcherReusesLane(t *testing.T) {
	direct := &rejectingQueue{ContextElementBase: NewContextElement(DispatcherKey), queue: make(testQueue, 8),
		reject: NewIllegalStateException(Ptr("closed"), nil)}
	limited := LimitedDispatcher(direct, 1)
	parent := NewJob(nil, true)
	defer parent.Cancel()
	scope := ScopeFor(parent)
	task := AsyncOn(scope, limited, func(context.Context, *Scope) int { t.Error("rejected task ran"); return 0 })
	if !task.IsCompleted() || task.GetCompletionExceptionOrNull() != direct.reject {
		t.Fatal("unreported rejection")
	}
	direct.reject = nil
	next := AsyncOn(scope, limited, func(context.Context, *Scope) int { return 42 })
	direct.queue.advance(t)
	direct.queue.advance(t)
	if !next.IsCompleted() || next.GetCompleted() != 42 {
		t.Fatal("rejection retained a lane")
	}
}

func TestConcurrentCompletionListenerRemoval(t *testing.T) {
	for range 20 {
		job := NewJob(nil, false)
		var observers [40]atomic.Int32
		var wg sync.WaitGroup
		for i := range observers {
			handle := OnJobCompletion(job, func(Throwable) { observers[i].Add(1) })
			if i%2 == 1 {
				wg.Go(handle.Dispose)
			}
		}
		wg.Go(func() { Complete(job, nil) })
		wg.Wait()
		for i := range observers {
			calls := observers[i].Load()
			if calls > 1 || i%2 == 0 && calls != 1 {
				t.Fatal(i, calls)
			}
		}
	}
}
