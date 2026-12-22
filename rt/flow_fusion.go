package rt

import (
	"context"
	"math"
	"sync/atomic"
)

// A cold channel flow is an immutable description. Adjacent buffer, flowOn
// and produceIn operations can share a single producer and wait queue.
// channelOptional represents a context change without an explicit buffer.
const channelOptional = -3

type channelFlowRef[T any] struct {
	upstream FlowRef[T]
	producer func(context.Context, *KotlinProducer[T])
	input    *CoroutineChannel[T]
	claim    *atomic.Bool
	ctx      context.Context
	capacity int
	overflow BufferOverflow
}

func (f *channelFlowRef[T]) KgoFlowView() Flow[any] { return WidenFlow[any](f.collect) }
func (f *channelFlowRef[T]) KgoFlow() Flow[T]       { return f.collect }
func ChannelFlowRef[T any](producer func(context.Context, *KotlinProducer[T])) FlowRef[T] {
	return &channelFlowRef[T]{producer: producer, capacity: ChannelBuffered}
}
func CallbackFlowRef[T any](producer func(context.Context, *KotlinProducer[T])) FlowRef[T] {
	return ChannelFlowRef(checkCallbackClose(producer))
}
func ChannelAsFlow[T any](ch *CoroutineChannel[T], consume bool) FlowRef[T] {
	f := &channelFlowRef[T]{input: ch, capacity: channelOptional}
	if consume {
		f.claim = new(atomic.Bool)
	}
	return f
}
func (f *channelFlowRef[T]) begin() {
	if f.claim != nil && !f.claim.CompareAndSwap(false, true) {
		panic(NewIllegalStateException(Ptr("ReceiveChannel.consumeAsFlow can be collected just once"), nil))
	}
}

func FlowOnRef[T any](source FlowRef[T], ctx context.Context) FlowRef[T] {
	if elementsOf(ctx)[JobKey] != nil {
		panic(NewIllegalArgumentException(Ptr("Flow context cannot contain a Job"), nil))
	}
	if len(elementsOf(ctx)) == 0 {
		return source
	}
	return fuseFlow(source, ctx, channelOptional, BufferOverflowSuspend)
}

func BufferRef[T any](source FlowRef[T], capacity int, overflow BufferOverflow) FlowRef[T] {
	switch capacity {
	case ChannelConflated:
		if overflow != BufferOverflowSuspend {
			panic(NewIllegalArgumentException(Ptr("CONFLATED requires the default overflow strategy"), nil))
		}
		capacity, overflow = 0, BufferOverflowDropOldest
	case ChannelBuffered:
	default:
		if capacity < 0 {
			panic(NewIllegalArgumentException(Ptr("Invalid buffer capacity"), nil))
		}
	}
	return fuseFlow(source, nil, capacity, overflow)
}

func combinedCapacity(upstream, downstream int) int {
	switch {
	case upstream == channelOptional:
		return downstream
	case downstream == channelOptional:
		return upstream
	case upstream == ChannelBuffered:
		return downstream
	case downstream == ChannelBuffered:
		return upstream
	default:
		return int(min(int64(upstream)+int64(downstream), int64(math.MaxInt32)))
	}
}

func fuseFlow[T any](source FlowRef[T], with context.Context, capacity int, overflow BufferOverflow) FlowRef[T] {
	if hot, ok := unprojected(source).(hotAccess); ok {
		state, _ := hot.hotKind()
		if (capacity == 0 || capacity == channelOptional) && overflow == BufferOverflowSuspend ||
			state && (capacity == 0 || capacity == 1 || capacity == ChannelBuffered) && overflow == BufferOverflowDropOldest {
			return source
		}
	}
	previous, ok := source.(*channelFlowRef[T])
	if !ok {
		return &channelFlowRef[T]{upstream: source, ctx: with, capacity: capacity, overflow: overflow}
	}
	merged := *previous
	// The first flowOn wins when two contexts have the same key.
	merged.ctx = ContextPlus(with, previous.ctx)
	if overflow == BufferOverflowSuspend {
		merged.capacity = combinedCapacity(previous.capacity, capacity)
	} else {
		// A downstream non-suspending overflow policy makes upstream
		// buffering unnecessary, including previously summed capacities.
		merged.capacity, merged.overflow = capacity, overflow
	}
	if previous.capacity == merged.capacity && previous.overflow == merged.overflow && Equals(previous.ctx, merged.ctx) {
		return previous
	}
	if previous.claim != nil {
		merged.claim = new(atomic.Bool)
	}
	return &merged
}

func (f *channelFlowRef[T]) produce(scope scoper) *CoroutineChannel[T] {
	f.begin()
	if f.input != nil && f.capacity == channelOptional {
		return f.input
	}
	capacity := f.capacity
	if capacity == channelOptional {
		capacity = ChannelBuffered
	}
	produce := f.producer
	if f.input != nil {
		produce = func(c context.Context, p *KotlinProducer[T]) { drainFlow(c, f.input, p.Send, f.claim != nil) }
	} else if f.upstream != nil {
		produce = func(c context.Context, p *KotlinProducer[T]) { f.upstream.KgoFlow()(c, p.Send) }
	}
	// Cancellation before the first dispatch must still run the producer's
	// finally and onCompletion blocks.
	return produceStarted(scope, f.ctx, capacity, f.overflow, CoroutineStartAtomic, produce)
}

func ProduceInRef[T any](source FlowRef[T], scope scoper) *CoroutineChannel[T] {
	if f, ok := source.(*channelFlowRef[T]); ok {
		return f.produce(scope)
	}
	return (&channelFlowRef[T]{upstream: source, capacity: ChannelBuffered}).produce(scope)
}

// A dispatcher-preserving flowOn changes context elements for upstream
// code only. Install a child frame on the same job, so immediately ready
// emissions remain synchronous and the collector sees its original context.
func flowSegment(ctx, target context.Context, run func(context.Context)) {
	if f, ok := ctx.(*Frame); ok {
		f.setChild(newFrame(target, f.dispatcher, func(next *Frame) {
			run(next)
			next.Then(1, next.End)
		}))
		return
	}
	MachineUnit(ctx, func(f *Frame) { flowSegment(f, target, run); f.Then(1, f.End) })
}

func (f *channelFlowRef[T]) collect(ctx context.Context, emit func(context.Context, T)) {
	if f.capacity == channelOptional {
		if f.input != nil {
			f.begin()
			drainFlow(ctx, f.input, emit, f.claim != nil)
			return
		}
		if f.upstream != nil {
			original := CurrentContext(ctx)
			upstream := ContextPlus(original, f.ctx)
			if SameReference(elementsOf(original)[DispatcherKey], elementsOf(upstream)[DispatcherKey]) {
				flowSegment(ctx, upstream, func(c context.Context) {
					f.upstream.KgoFlow()(c, func(step context.Context, v T) {
						flowSegment(step, original, func(back context.Context) { emit(back, v) })
					})
				})
				return
			}
		}
	}
	MachineUnit(ctx, func(frame *Frame) {
		CoroutineScopeUnit(frame, func(c context.Context, s *Scope) {
			drainFlow(c, f.produce(s), emit, true)
		})
		frame.Then(1, frame.End)
	})
}

// A shared stream can own the upstream buffer directly. Channel builders
// retain their own queue, since the producer block needs a ProducerScope.
type SharingConfig[T any] struct {
	Source   FlowRef[T]
	Context  context.Context
	Extra    int
	Overflow BufferOverflow
}

func ConfigureSharing[T any](source FlowRef[T], replay int) *SharingConfig[T] {
	if replay < 0 {
		panic(NewIllegalArgumentException(Ptr("Negative replay"), nil))
	}
	cfg := &SharingConfig[T]{Source: source, Context: EmptyContext, Extra: max(0, 64-replay)}
	plan, ok := source.(*channelFlowRef[T])
	if !ok || plan.producer != nil {
		return cfg
	}
	if plan.input != nil {
		cfg.Source = ChannelAsFlow(plan.input, plan.claim != nil)
	} else {
		cfg.Source = plan.upstream
	}
	if plan.ctx != nil {
		cfg.Context = plan.ctx
	}
	cfg.Overflow = plan.overflow
	switch plan.capacity {
	case channelOptional, ChannelBuffered, 0:
		if plan.overflow != BufferOverflowSuspend {
			cfg.Extra = 0
			if replay == 0 {
				cfg.Extra = 1
			}
		} else if plan.capacity == 0 {
			cfg.Extra = 0
		}
	default:
		cfg.Extra = plan.capacity
	}
	return cfg
}
