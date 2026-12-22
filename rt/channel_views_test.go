package rt

import (
	"context"
	"sync"
	"sync/atomic"
	"testing"
)

func TestChannelViewSharesQueueAndClose(t *testing.T) {
	base := NewCoroutineChannel[*int](2, BufferOverflowSuspend, nil)
	output := ProjectChannel[any](base)
	if !SameReference(base, output) || ProjectChannel[*int](output) != base {
		t.Fatal("different identity")
	}
	if !base.TrySend(nil).IsSuccess() || !base.TrySend(Ptr(42)).IsSuccess() {
		t.Fatal("buffer")
	}
	var closed atomic.Int32
	output.InvokeOnClose(func(Throwable) { closed.Add(1) })
	if !base.Close(nil) || output.Close(nil) || closed.Load() != 1 {
		t.Fatal("close not shared")
	}
	if first := output.TryReceive(); !first.IsSuccess() || first.GetOrThrow() != nil {
		t.Fatal("null element")
	}
	if output.TryReceive().GetOrThrow() != 42 || !base.IsClosedForReceive() {
		t.Fatal("buffer not shared")
	}
}

func TestChannelViewClaimsEachElementOnce(t *testing.T) {
	const n = 64
	for range 20 {
		var seen [n]atomic.Int32
		base := NewCoroutineChannel[int](n, BufferOverflowSuspend, func(i int) { seen[i].Add(1) })
		for i := range n {
			base.TrySend(i)
		}
		view := ProjectChannel[any](base)
		var group sync.WaitGroup
		for range 4 {
			group.Go(func() {
				for {
					item := view.TryReceive()
					if !item.IsSuccess() {
						return
					}
					seen[item.GetOrThrow().(int)].Add(1)
				}
			})
		}
		group.Go(func() { view.Cancel(nil) })
		group.Wait()
		for i := range seen {
			if seen[i].Load() != 1 {
				t.Fatal("lost or duplicated delivery", i)
			}
		}
	}
}

func TestProducerRetainsJobAfterCompletion(t *testing.T) {
	owner := NewJob(nil, false)
	ch := ProduceWithCompletion(ScopeFor(owner), nil, 1, CoroutineStartUndispatched, nil, func(ctx context.Context, p *KotlinProducer[int]) {
		if CurrentJob(ctx) != CastJob(p, "Job", false, false) {
			t.Fatal("producer job was replaced")
		}
		p.TrySend(8)
	})
	job := CastJob(ch, "Job", false, false)
	p := CastProducerScope[any](job, "ProducerScope", false, false)
	if !job.IsCompleted() || !SameReference(p, ch) || !SameReference(ch, job) {
		t.Fatal("producer identity")
	}
	if p.TryReceive().GetOrThrow() != 8 || !ch.IsClosedForReceive() {
		t.Fatal("missing element")
	}
	owner.Cancel()
}
