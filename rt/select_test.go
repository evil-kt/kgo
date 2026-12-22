package rt

import (
	"context"
	"runtime"
	"sync"
	"sync/atomic"
	"testing"
)

func parkedSelect[R any](ctx context.Context, queue dispatcher, build func(*SelectBuilder[R]), finish func(outcome)) {
	frame := newFrame(ctx, queue, func(f *Frame) {
		x := Select(f, false, build)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, x)) })
	})
	frame.finish = finish
	drive(frame)
}

func TestSelectPreservesLosers(t *testing.T) {
	a := NewCoroutineChannel[int](1, BufferOverflowSuspend, nil)
	b := NewCoroutineChannel[int](1, BufferOverflowSuspend, nil)
	first := func(_ context.Context, v int) int { return v }
	for i := range 500 {
		a.TrySend(i)
		b.TrySend(1 + i)
		got := Select(context.Background(), false, func(s *SelectBuilder[int]) {
			SelectRegister1(s, OnReceive(a), first)
			SelectRegister1(s, OnReceive(b), first)
			SelectTimeout(s, 0, func(context.Context) int { return -1 })
		})
		if got != i || b.TryReceive().Value() != i+1 || !a.TryReceive().IsFailure() {
			t.Fatal(got, i)
		}
	}
	if err := thrown(func() {
		Select(context.Background(), false, func(s *SelectBuilder[int]) {
			SelectRegister1(s, OnReceive(a), first)
			SelectRegister1(s, OnReceive(a), first)
		})
	}); err == nil || err.Kind() != "IllegalStateException" || a.receivers.Len() != 0 {
		t.Fatal(err)
	}
}

func TestSelectRacingRendezvous(t *testing.T) {
	const n = 500
	q := make(testQueue, n*4)
	for range n {
		a := NewCoroutineChannel[int](0, BufferOverflowSuspend, nil)
		b := NewCoroutineChannel[int](0, BufferOverflowSuspend, nil)
		var left, right int
		var start sync.WaitGroup
		start.Add(2)
		finished := make(chan struct{}, 2)
		choose := func(in, out *CoroutineChannel[int], v int, result *int) {
			start.Done()
			start.Wait()
			parkedSelect(context.Background(), q, func(s *SelectBuilder[int]) {
				SelectRegister1(s, OnReceive(in), func(_ context.Context, x int) int { return x })
				SelectRegister2(s, OnSend(out), v, func(_ context.Context, c *CoroutineChannel[int]) int { return -v })
			}, func(r outcome) { *result = r.value.(int) })
			finished <- struct{}{}
		}
		go choose(a, b, 1, &left)
		go choose(b, a, 2, &right)
		<-finished
		<-finished
		for left == 0 || right == 0 {
			q.advance(t)
		}
		if left+right != 0 || left != -1 && left != 2 {
			t.Fatalf("two independent winners %d %d", left, right)
		}
		if len(q) != 0 || a.receivers.Len()+b.receivers.Len()+a.senders.Len()+b.senders.Len() != 0 {
			t.Fatal("stale waiter")
		}
	}
}

func TestSelectParkedCancellation(t *testing.T) {
	const n = 3000
	q := make(testQueue, n)
	c := NewCoroutineChannel[int](0, BufferOverflowSuspend, nil)
	d := NewCompletable[int](nil)
	ctx, cancel := context.WithCancel(context.Background())
	var finished int
	first := func(_ context.Context, x int) int { return x }
	baseline := runtime.NumGoroutine()
	for range n {
		parkedSelect(ctx, q, func(s *SelectBuilder[int]) {
			SelectRegister1(s, OnReceive(c), first)
			SelectRegister1(s, OnAwait(d), first)
			SelectTimeout(s, 60_000, func(context.Context) int { return -1 })
		}, func(r outcome) {
			if _, ok := r.failure.(CancellationException); !ok {
				t.Errorf("expected cancellation, got %v", r.failure)
			}
			finished++
		})
	}
	added := runtime.NumGoroutine() - baseline
	if added > 20 || finished != 0 || c.receivers.Len() != n {
		t.Fatalf("parked %d, added workers %d", c.receivers.Len(), added)
	}
	t.Logf("parked %d selects with 3 clauses, additional goroutines %d", n, added)
	cancel()
	for range n {
		q.advance(t)
	}
	if c.receivers.Len() != 0 || finished != n || !d.Complete(12) || len(q) != 0 {
		t.Fatal("completion or cancellation leaked")
	}
}

func TestSelectPromptDelivery(t *testing.T) {
	q := make(testQueue, 4)
	var undelivered atomic.Int32
	c := NewCoroutineChannel[int](0, BufferOverflowSuspend, func(value int) { undelivered.Add(int32(value)) })
	ctx, cancel := context.WithCancel(context.Background())
	var result outcome
	parkedSelect(ctx, q, func(s *SelectBuilder[int]) {
		SelectRegister1(s, OnReceive(c), func(_ context.Context, v int) int { return v })
	}, func(r outcome) { result = r })
	if !c.TrySend(11).IsSuccess() {
		t.Fatal("no pending receiver")
	}
	cancel()
	q.advance(t)
	if _, ok := result.failure.(CancellationException); !ok || undelivered.Load() != 11 {
		t.Fatalf("no prompt cancellation: %v %d", result, undelivered.Load())
	}
}
