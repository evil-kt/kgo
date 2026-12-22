package rt

import (
	"context"
	"slices"
	"sync"
	"testing"
)

func TestStateFlowCAS(t *testing.T) {
	h := NewStateFlow(0)
	const writers = 8
	const items = 500
	var wg sync.WaitGroup
	for range writers {
		wg.Add(1)
		go func() {
			defer wg.Done()
			for range items {
				for {
					old := h.Value()
					if h.CompareAndSet(old, old+1) {
						break
					}
				}
			}
		}()
	}
	wg.Wait()
	if h.Value() != writers*items || !slices.Equal(h.ReplayCache(), []int{writers * items}) {
		t.Fatal(h.Value())
	}
}
func TestSharedFlowReplayAndReset(t *testing.T) {
	h := NewSharedFlow[int](2, 0, BufferOverflowSuspend)
	for i := range 10 {
		if !h.TryEmit(i) {
			t.Fatal(i)
		}
	}
	old := h.subscribe()
	if !slices.Equal(h.ReplayCache(), []int{8, 9}) {
		t.Fatal(h.ReplayCache())
	}
	h.ResetReplayCache()
	latest := h.subscribe()
	if len(h.ReplayCache()) != 0 || h.TryEmit(10) {
		t.Fatal("reset must not discard backlog owned by a slow subscriber")
	}
	if v, ok := h.take(nil, old); !ok || v != 8 {
		t.Fatal(v)
	}
	if !h.TryEmit(10) {
		t.Fatal("slot was not freed")
	}
	if v, ok := h.take(nil, latest); !ok || v != 10 {
		t.Fatal(v)
	}
	if v, ok := h.take(nil, old); !ok || v != 9 {
		t.Fatal(v)
	}
	h.unsubscribe(old)
	h.unsubscribe(latest)
	if !slices.Equal(h.ReplayCache(), []int{10}) {
		t.Fatal(h.ReplayCache())
	}
}
func TestSharedFlowRendezvousCancellation(t *testing.T) {
	h := NewSharedFlow[int](0, 0, BufferOverflowSuspend)
	a, b := h.subscribe(), h.subscribe()
	q := make(testQueue, 4)
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	var result outcome
	send := func(ctx context.Context, n int) {
		f := newFrame(ctx, q, func(f *Frame) { h.Emit(f, n); f.Then(1, f.End) })
		f.finish = func(r outcome) { result = r }
		drive(f)
	}
	send(ctx, 1)
	send(context.Background(), 2)
	if v, _ := h.take(nil, a); v != 1 {
		t.Fatal(v)
	}
	cancel()
	q.advance(t)
	if _, ok := result.failure.(CancellationException); !ok {
		t.Fatal(result)
	}
	if v, _ := h.take(nil, b); v != 2 {
		t.Fatal(v)
	}
	if len(q) != 0 {
		t.Fatal("premature completion while another subscriber is still registered")
	}
	h.unsubscribe(a)
	q.advance(t)
	if result.failure != nil {
		t.Fatal(result.failure)
	}
	h.unsubscribe(b)
	if h.senders.Len() != 0 || h.rendezvous != nil || h.values.Len() != 0 {
		t.Fatal("retained emitter")
	}
}
