package rt

import (
	"context"
	"sync/atomic"
)

// Drain always emits on the collector's frame. The channel producer and
// collector can therefore use different dispatchers without blocking either.
func drainFlow[T any](ctx context.Context, ch *CoroutineChannel[T], emit func(context.Context, T), consume bool) {
	MachineUnit(ctx, func(f *Frame) {
		if consume {
			f.OnExit(func(_ *Frame) { ch.Cancel(nil) })
		}
		iter := ch.Iterator()
		var loop func()
		loop = func() {
			ThrowIfCancelled(f.Context)
			more := iter.HasNext(f)
			f.Then(1, func() {
				if !FrameResult(f, more) {
					f.End()
					return
				}
				emit(f, iter.Next())
				f.Then(2, loop)
			})
		}
		loop()
	})
}

func ConsumeAsFlow[T any](ch *CoroutineChannel[T]) Flow[T] {
	var once atomic.Bool
	return func(ctx context.Context, emit func(context.Context, T)) {
		if !once.CompareAndSwap(false, true) {
			panic(NewIllegalStateException(Ptr("ReceiveChannel.consumeAsFlow can be collected just once"), nil))
		}
		drainFlow(ctx, ch, emit, true)
	}
}

func ChannelFlow[T any](with context.Context, capacity int, overflow BufferOverflow, block func(context.Context, *KotlinProducer[T])) Flow[T] {
	return func(ctx context.Context, emit func(context.Context, T)) {
		MachineUnit(ctx, func(f *Frame) {
			CoroutineScopeUnit(f, func(ctx context.Context, s *Scope) {
				c := produceWithOverflow(s, with, capacity, overflow, block)
				drainFlow(ctx, c, emit, true)
			})
			f.Then(1, f.End)
		})
	}
}

func FlowBuffer[T any](flow Flow[T], with context.Context, capacity int, overflow BufferOverflow) Flow[T] {
	if with != nil && elementsOf(with)[JobKey] != nil {
		panic(NewIllegalArgumentException(Ptr("Flow context cannot contain a Job"), nil))
	}
	if capacity < 0 && capacity != ChannelBuffered && capacity != ChannelConflated || capacity == ChannelConflated && overflow != BufferOverflowSuspend {
		panic(NewIllegalArgumentException(Ptr("Invalid buffer configuration"), nil))
	}
	return ChannelFlow(with, capacity, overflow, func(ctx context.Context, p *KotlinProducer[T]) {
		flow(ctx, p.Send)
	})
}
func ProduceIn[T any](flow Flow[T], scope scoper) *CoroutineChannel[T] {
	return ProduceChannel(scope, nil, ChannelBuffered, func(ctx context.Context, p *KotlinProducer[T]) {
		flow(ctx, p.Send)
	})
}

// AwaitClose installs a single close handler. The cleanup runs when the
// producer resumes, including after consumer cancellation.
func (p *KotlinProducer[T]) AwaitClose(ctx context.Context, cleanup func()) {
	MachineUnit(ctx, func(f *Frame) {
		if CurrentJob(f.Context) != p.producer {
			panic(NewIllegalStateException(Ptr("awaitClose must run in the producer context"), nil))
		}
		f.OnExit(func(_ *Frame) { cleanup() })
		w := f.pause(true)
		w.immediate = true
		p.InvokeOnClose(func(Throwable) { w.resolve(nil, nil) })
		f.Then(1, f.End)
	})
}
