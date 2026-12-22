package rt

import "context"

// FlowRef is the Kotlin-facing value. The operator ABI remains Flow[T].
// Obtain the callable only when invoking an operator. A SharedFlow or a
// user-defined Flow can therefore round-trip through Flow<T> and Any
// without losing identity or exposing a mutable implementation.
type FlowRef[T any] interface {
	flowAccess
	KgoFlow() Flow[T]
}

func (f Flow[T]) KgoFlow() Flow[T]      { return f }
func (h *HotFlow[T]) KgoFlow() Flow[T]  { return h.AsFlow() }
func (f Flow[T]) Equals(other any) bool { return SameReference(f, other) }

// The projection only converts values. It cannot collect or dispatch at
// creation time. Always point to the original implementation for casts.
type flowProjection[T any] struct {
	original flowAccess
	run      Flow[T]
}

func (p *flowProjection[T]) projectedSource() any   { return p.original }
func (p *flowProjection[T]) KgoFlow() Flow[T]       { return p.run }
func (p *flowProjection[T]) KgoFlowView() Flow[any] { return p.original.KgoFlowView() }

func WidenFlowRef[D, S any](source FlowRef[S]) FlowRef[D] {
	if isNilValue(source) {
		return nil
	}
	original := unprojected(source)
	if same, ok := original.(FlowRef[D]); ok {
		return same
	}
	return &flowProjection[D]{
		original: original.(flowAccess),
		run: func(c context.Context, emit func(context.Context, D)) {
			source.KgoFlow()(c, func(ctx context.Context, v S) { emit(ctx, Widen[D](Erase(v))) })
		},
	}
}

func CastFlow[T any](value any, kind string, nullable, safe bool) FlowRef[T] {
	v := flowSource(value, kind, nullable, safe)
	if v == nil {
		return nil
	}
	if same, ok := v.(FlowRef[T]); ok {
		return same
	}
	original := v.(flowAccess)
	return &flowProjection[T]{
		original: original,
		run: func(c context.Context, emit func(context.Context, T)) {
			original.KgoFlowView()(c, func(ctx context.Context, item any) { emit(ctx, Widen[T](item)) })
		},
	}
}

func CombineViews[T any](sources []FlowRef[T]) Flow[*KArray[T]] {
	inputs := make([]Flow[T], len(sources))
	for i, source := range sources {
		inputs[i] = source.KgoFlow()
	}
	return CombineMany(inputs)
}
