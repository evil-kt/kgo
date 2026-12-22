package rt

import (
	"context"
	"runtime"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

// This dispatcher leaves a deterministic window between accepting a resume
// and running the continuation. It also makes duplicate resumes observable.
type testQueue chan func()

func (q testQueue) dispatch(f func()) { q <- f }
func (q testQueue) advance(t *testing.T) {
	t.Helper()
	select {
	case step := <-q:
		step()
	case <-time.After(4 * time.Second):
		t.Fatal("no runnable frame")
	}
}

func parkedRead[T any](ctx context.Context, d dispatcher, c *CoroutineChannel[T], finish func(outcome)) {
	f := newFrame(ctx, d, func(f *Frame) {
		v := c.Receive(f)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, v)) })
	})
	f.finish = finish
	drive(f)
}
func parkedWrite[T any](ctx context.Context, d dispatcher, c *CoroutineChannel[T], v T, finish func(outcome)) {
	f := newFrame(ctx, d, func(f *Frame) {
		c.Send(f, v)
		f.Then(1, func() { f.End() })
	})
	f.finish = finish
	drive(f)
}

func TestCoroutineChannelFIFO(t *testing.T) {
	const n = 3000
	q := make(testQueue, n)
	c := NewCoroutineChannel[int](0, BufferOverflowSuspend, nil)
	before := runtime.NumGoroutine()
	finished := 0
	for i := range n {
		parkedRead(context.Background(), q, c, func(r outcome) {
			if r.failure != nil || r.value != i {
				t.Fatalf("waiter %d: %+v", i, r)
			}
			finished++
		})
	}
	if delta := runtime.NumGoroutine() - before; delta > 10 {
		t.Fatalf("%d parked waiters grew the Go routine count by %d", n, delta)
	}
	if c.receivers.Len() != n {
		t.Fatal("missing receivers")
	}
	for i := range n {
		if !c.TrySend(i).IsSuccess() {
			t.Fatalf("send %d failed", i)
		}
	}
	for range n {
		q.advance(t)
	}
	if finished != n || c.receivers.Len() != 0 || len(q) > 0 {
		t.Fatal("unbalanced receive queue")
	}
}
func TestCoroutineChannelPromptCancellation(t *testing.T) {
	q := make(testQueue, 2)
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	var lost []int
	c := NewCoroutineChannel[int](0, BufferOverflowSuspend, func(v int) { lost = append(lost, v) })
	var result outcome
	parkedRead(ctx, q, c, func(r outcome) { result = r })
	if !c.TrySend(42).IsSuccess() {
		t.Fatal("send was not paired")
	}
	cancel()
	q.advance(t)
	if _, ok := result.failure.(CancellationException); !ok || len(lost) != 1 || lost[0] != 42 {
		t.Fatalf("lost=%v reply=%+v", lost, result)
	}
}
func TestCoroutineChannelCancelRaces(t *testing.T) {
	for i := 0; i < 400; i++ {
		var discarded, received atomic.Int64
		q := make(testQueue, 4)
		c := NewCoroutineChannel[int](0, BufferOverflowSuspend, func(v int) { discarded.Add(int64(v)) })
		ctx, cancel := context.WithCancel(context.Background())
		completed := 0
		parkedWrite(ctx, q, c, 1, func(r outcome) { completed++ })
		var wg sync.WaitGroup
		wg.Add(3)
		go func() { defer wg.Done(); cancel() }()
		go func() {
			defer wg.Done()
			if c.TryReceive().IsSuccess() {
				received.Add(1)
			}
		}()
		go func() { defer wg.Done(); c.Cancel(nil) }()
		wg.Wait()
		q.advance(t)
		if completed != 1 || len(q) != 0 || received.Load()+discarded.Load() != 1 {
			t.Fatalf("iteration %d resumed=%d delivered=%d discarded=%d", i, completed, received.Load(), discarded.Load())
		}
		c.mu.Lock()
		remaining := c.senders.Len()
		c.mu.Unlock()
		if remaining != 0 {
			t.Fatalf("retained sender %d", i)
		}
	}
}
func TestCancellableHandlerOnDispatchCancellation(t *testing.T) {
	q := make(testQueue, 1)
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	var c *CancellableContinuation[int]
	called := 0
	f := newFrame(ctx, q, func(f *Frame) {
		n := SuspendCancellable(f, func(x *CancellableContinuation[int]) { c = x; x.InvokeOnCancellation(func(Throwable) { called++ }) })
		f.Then(1, func() { ReturnValue(f, FrameResult(f, n)) })
	})
	f.finish = func(r outcome) {
		if r.failure == nil {
			t.Fatal("missed cancellation")
		}
	}
	drive(f)
	c.wait.resolve(4, nil)
	cancel()
	q.advance(t)
	if called != 1 || c.IsCancelled() || !c.IsCompleted() {
		t.Fatalf("handler called %d", called)
	}
}
func TestChannelNativeTransition(t *testing.T) {
	q := make(testQueue, 4)
	c := NewCoroutineChannel[int](0, BufferOverflowSuspend, nil)
	var result outcome
	parkedRead(context.Background(), q, c, func(r outcome) { result = r })
	raw := c.AsGo()
	select {
	case raw <- 9:
	case <-time.After(time.Second):
		t.Fatal("receive did not migrate")
	}
	q.advance(t)
	if result.value != 9 || c.AsGo() != raw {
		t.Fatalf("bad receive after projection: %+v", result)
	}
	other := NewCoroutineChannel[int](1, BufferOverflowSuspend, nil)
	other.TrySend(7)
	parkedWrite(context.Background(), q, other, 8, func(r outcome) { result = r })
	out := other.AsGo()
	if <-out != 7 {
		t.Fatal("lost buffered value")
	}
	q.advance(t)
	if result.failure != nil || <-out != 8 {
		t.Fatal("lost pending sender")
	}
}
