package rt

import (
	"context"
	"slices"
	"sync"
	"testing"
	"time"
)

func TestBroadcastBackpressureDoesNotPartiallyPublish(t *testing.T) {
	b := NewBroadcastChannel[int](1)
	x, y := b.OpenSubscription(), b.OpenSubscription()
	if !b.TrySend(1).IsSuccess() || x.TryReceive().GetOrThrow() != 1 {
		t.Fatal("initial offer")
	}
	if b.TrySend(2).IsSuccess() || !x.TryReceive().IsFailure() {
		t.Fatal("partial broadcast")
	}
	y.Cancel(nil)
	if !b.TrySend(3).IsSuccess() || x.TryReceive().GetOrThrow() != 3 {
		t.Fatal("cancelled subscription retained")
	}
	b.Close(nil)
	if !x.TryReceive().IsClosed() || !b.OpenSubscription().TryReceive().IsClosed() {
		t.Fatal("close not propagated")
	}
}

func TestBroadcastConflationAndNull(t *testing.T) {
	b := ConflatedBroadcast[*int](nil)
	x := b.OpenSubscription()
	if !b.BroadcastResult().IsSuccess() || x.TryReceive().GetOrThrow() != nil {
		t.Fatal("lost initial null")
	}
	for i := range 3 {
		b.TrySend(Ptr(i))
	}
	late := b.OpenSubscription()
	if *x.TryReceive().GetOrThrow() != 2 || *late.TryReceive().GetOrThrow() != 2 {
		t.Fatal("stale state")
	}
	if !x.TryReceive().IsFailure() {
		t.Fatal("conflation retained more than one element")
	}
	b.Cancel(nil)
	if b.BroadcastResult().IsSuccess() || !x.IsClosedForReceive() || !late.IsClosedForReceive() {
		t.Fatal("retained after cancellation")
	}
}

func TestBroadcastSubscribersSeeOneOrder(t *testing.T) {
	const n = 40
	ctx, stop := context.WithTimeout(context.Background(), 10*time.Second)
	defer stop()
	b := NewBroadcastChannel[int](3)
	x, y := b.OpenSubscription(), b.OpenSubscription()
	var producers, consumers sync.WaitGroup
	var a, d []int
	read := func(c *CoroutineChannel[int], out *[]int) {
		for range n {
			*out = append(*out, c.Receive(ctx))
		}
	}
	consumers.Go(func() { read(x, &a) })
	consumers.Go(func() { read(y, &d) })
	for i := range n {
		producers.Go(func() { b.Send(ctx, i) })
	}
	producers.Wait()
	b.Close(nil)
	consumers.Wait()
	if !slices.Equal(a, d) {
		t.Fatalf("inconsistent order %v / %v", a, d)
	}
	slices.Sort(a)
	for i, v := range a {
		if i != v {
			t.Fatal("lost or duplicated", a)
		}
	}
	x.CheckQueue()
	y.CheckQueue()
}

func TestBroadcastSubscriptionChurn(t *testing.T) {
	b := NewBroadcastChannel[int](2)
	base := b.OpenSubscription()
	var wg sync.WaitGroup
	for range 5 {
		wg.Go(func() {
			for range 80 {
				s := b.OpenSubscription()
				s.TryReceive()
				s.Cancel(nil)
			}
		})
	}
	wg.Go(func() {
		for i := range 200 {
			b.TrySend(i)
			base.TryReceive()
		}
	})
	wg.Wait()
	b.Cancel(nil)
	if len(b.broadcast.subscribers) != 0 || b.broadcast.pending.Len() != 0 {
		t.Fatal("unreleased subscribers")
	}
}
