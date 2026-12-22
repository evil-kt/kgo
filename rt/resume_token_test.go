package rt

import (
	"context"
	"sync"
	"sync/atomic"
	"testing"
)

func TestTryResumePublishesOnce(t *testing.T) {
	q := make(testQueue, 4)
	var c *CancellableContinuation[int]
	var result outcome
	f := newFrame(context.Background(), q, func(f *Frame) {
		immediate := SuspendCancellable(f, func(cont *CancellableContinuation[int]) { c = cont })
		f.Then(1, func() { ReturnValue(f, FrameResult(f, immediate)) })
	})
	f.finish = func(r outcome) { result = r }
	drive(f)
	var group sync.WaitGroup
	var wins atomic.Int32
	var token any
	var winner int
	for i := range 128 {
		group.Go(func() {
			if value := c.TryResume(i, nil); value != nil {
				wins.Add(1)
				token = value
				winner = i
			}
		})
	}
	group.Wait()
	if token == nil || len(q) != 0 || wins.Load() != 1 || !c.IsCompleted() {
		t.Fatal("reservation was not exclusive")
	}
	for range 64 {
		group.Go(func() { c.CompleteResume(token) })
	}
	group.Wait()
	if len(q) != 1 {
		t.Fatalf("published %d times", len(q))
	}
	q.advance(t)
	if result.value != winner || result.failure != nil {
		t.Fatal(result)
	}
}

func TestReservedContinuationCancelledBeforeDispatch(t *testing.T) {
	q := make(testQueue, 2)
	ctx, cancel := context.WithCancel(context.Background())
	var c *CancellableContinuation[int]
	var result outcome
	var lost, handled int
	f := newFrame(ctx, q, func(f *Frame) {
		x := SuspendCancellable(f, func(cont *CancellableContinuation[int]) { c = cont })
		f.Then(1, func() { ReturnValue(f, FrameResult(f, x)) })
	})
	f.finish = func(r outcome) { result = r }
	drive(f)
	c.InvokeOnCancellation(func(Throwable) { handled++ })
	key := new(int)
	token := c.TryResumeResource(42, key, func(_ Throwable, value int, original context.Context) {
		if original != ctx {
			t.Error("wrong continuation context")
		}
		lost += value
	})
	if c.TryResume(42, key) != token || c.TryResume(42, new(int)) != nil {
		t.Fatal("incorrect idempotence")
	}
	cancel()
	c.CompleteResume(token)
	q.advance(t)
	if _, ok := result.failure.(CancellationException); !ok || handled != 1 || lost != 42 || c.IsCancelled() || !c.IsCompleted() {
		t.Fatal(result, handled, lost)
	}
}

func TestFaultDuringRegistration(t *testing.T) {
	q := make(testQueue, 2)
	var disposed int
	boom := NewRuntimeException(Ptr("registration failed"), nil)
	var waiter *suspension
	f := newFrame(context.Background(), q, func(f *Frame) {
		waiter = f.pause(true)
		waiter.onDispose(func() { disposed++ })
		panic(boom)
	})
	f.finish = func(r outcome) {
		if r.failure != boom {
			t.Fatal(r)
		}
	}
	drive(f)
	if disposed != 1 || waiter.frame != nil || waiter.resolve(5, nil) || len(q) != 0 {
		t.Fatal("aborted registration retained its frame")
	}
}
