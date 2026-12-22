package rt

import (
	"context"
	"sync"
	"testing"
)

// Two locks become available at once. Exactly one can be transferred
// to the selected block. The loser must be immediately available.
func TestSelectMutexSimultaneousRelease(t *testing.T) {
	queue := make(testQueue, 4)
	for range 300 {
		a, b := NewSuspendMutex(true), NewSuspendMutex(true)
		var result outcome
		owner := new(int)
		action := func(_ context.Context, m *PermitPool) *PermitPool {
			if !m.Holds(owner) {
				t.Fatal("selection lost the registered owner")
			}
			return m
		}
		parkedSelect(context.Background(), queue, func(s *SelectBuilder[*PermitPool]) {
			SelectRegister2(s, OnLock(a), any(owner), action)
			SelectRegister2(s, OnLock(b), any(owner), action)
		}, func(r outcome) { result = r })
		var releases sync.WaitGroup
		releases.Add(2)
		for _, m := range []*PermitPool{a, b} {
			go func() { defer releases.Done(); m.Release(nil) }()
		}
		releases.Wait()
		queue.advance(t)
		first, ok := result.value.(*PermitPool)
		if !ok || result.failure != nil || len(queue) != 0 {
			t.Fatal("missing or duplicate completion", result)
		}
		second := b
		if first == b {
			second = a
		}
		if second.Available() != 1 || first.Available() != 0 || first.queue.Len() != 0 || second.queue.Len() != 0 {
			t.Fatal("lost mutex or queued registration")
		}
		first.Release(owner)
	}
}

func TestSelectMutexCancelledBeforeDelivery(t *testing.T) {
	queue := make(testQueue, 4)
	for range 150 {
		ctx, cancel := context.WithCancel(context.Background())
		mutex := NewSuspendMutex(true)
		var result outcome
		parkedSelect(ctx, queue, func(s *SelectBuilder[int]) {
			SelectRegister2(s, OnLock(mutex), nil, func(context.Context, *PermitPool) int {
				t.Fatal("cancelled block ran")
				return 0
			})
		}, func(r outcome) { result = r })
		mutex.Release(nil)
		if mutex.Available() != 0 {
			t.Fatal("missing reservation")
		}
		cancel()
		queue.advance(t)
		if _, ok := result.failure.(CancellationException); !ok || !mutex.Try(nil) || mutex.queue.Len() != 0 {
			t.Fatal("cancelled selection retained lock", result)
		}
		mutex.Release(nil)
	}
}

func TestLazyCancellationCompletesImmediately(t *testing.T) {
	RunBlockingCPSUnit(func(_ context.Context, s *Scope) {
		for range 200 {
			d := AsyncStart(s, nil, CoroutineStartLazy, func(context.Context, *Scope) int { panic("started") })
			d.Cancel()
			if !d.IsCompleted() || !d.IsCancelled() || d.Start() {
				t.Fatal("cancelled lazy job still pending")
			}
			failure, ok := JobCancellation(d).(JobCancellationException)
			if !ok || failure.CancelledJob() != d {
				t.Fatal("job identity was not preserved", failure)
			}
		}
	})
}
