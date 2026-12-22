package rt

import (
	"context"
	"slices"
	"sync/atomic"
	"testing"
)

func TestLatestArrayOwnershipAndCleanup(t *testing.T) {
	gate := NewCoroutineChannel[struct{}](1, BufferOverflowSuspend, nil)
	var stopped atomic.Int32
	source := func(value int, wait bool) Flow[int] {
		return func(ctx context.Context, emit func(context.Context, int)) {
			MachineUnit(ctx, func(f *Frame) {
				f.OnExit(func(*Frame) { stopped.Add(1) })
				emit(f, value)
				f.Then(1, func() {
					if !wait {
						AwaitCancellation(f)
						f.Then(2, f.End)
						return
					}
					gate.Receive(f)
					f.Then(3, func() { emit(f, value+1); f.Then(4, f.End) })
				})
			})
		}
	}
	for range 12 {
		stopped.Store(0)
		left, right := source(1, true), source(10, false)
		inputs := []Flow[int]{left, right}
		sequence := FlowTake(CombineMany(inputs), 2)
		inputs[1] = left
		var recent []*KArray[int]
		RunBlockingOnUnit(DispatchersDefault, func(c context.Context, _ *Scope) {
			sequence(c, func(consumer context.Context, value *KArray[int]) {
				recent = append(recent, value)
				if len(recent) == 1 {
					value.Set(1, 99)
					gate.TrySend(struct{}{})
				}
				Yield(consumer)
			})
		})
		if stopped.Load() != 2 || len(recent) != 2 || SameReference(recent[0], recent[1]) ||
			!slices.Equal(recent[0].Values(), []int{1, 99}) || !slices.Equal(recent[1].Values(), []int{2, 10}) {
			t.Fatalf("snapshot or cleanup failure after %d emissions, %d exits", len(recent), stopped.Load())
		}
	}
}
func TestSubscriptionBeforeReplay(t *testing.T) {
	source := NewSharedFlow[int](1, 0, BufferOverflowSuspend)
	source.TryEmit(7)
	subscribed := OnSubscription(source, func(c context.Context, emit func(context.Context, int)) {
		if source.SubscriptionCount().Value() != 1 {
			t.Error("subscription has not been installed")
		}
		emit(c, 5)
	})
	wrapped := OnSubscription(subscribed, func(c context.Context, emit func(context.Context, int)) {
		emit(c, 6)
	})
	for range 7 {
		var got []int
		RunBlockingCPSUnit(func(c context.Context, _ *Scope) {
			FlowTake(wrapped.AsFlow(), 3)(c, func(consumer context.Context, v int) {
				got = append(got, v)
				Yield(consumer)
			})
		})
		if source.SubscriptionCount().Value() != 0 || !slices.Equal(got, []int{5, 6, 7}) ||
			!slices.Equal(wrapped.ReplayCache(), []int{7}) {
			t.Fatal("subscription state lost", got)
		}
	}
}
