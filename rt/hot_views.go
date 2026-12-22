package rt

import "context"

// A read-only view exposes only the requested interface. In particular,
// asSharedFlow() on a state flow does not expose its state or its setter.
// Value, replay and subscriptions all stay attached to the original flow.
func ReadOnlyHotFlow[T any](h *HotFlow[T], state bool) *HotFlow[T] {
	return &HotFlow[T]{source: h, state: state}
}

type hotAccess interface {
	hotKind() (state, mutable bool)
	hotValue() any
	hotReplay() []any
	hotFlow([]subscriptionAction[any]) Flow[any]
	hotEmit(context.Context, any)
	hotTryEmit(any) bool
	hotUpdate(any, any, bool) bool
	SubscriptionCount() *HotFlow[int]
	ResetReplayCache()
}

func (h *HotFlow[T]) projectedSource() any { return h.projected }
func (h *HotFlow[T]) hotKind() (bool, bool) {
	if h.projected != nil {
		return h.projected.hotKind()
	}
	return h.state || h.counter, h.source == nil && !h.counter
}
func (h *HotFlow[T]) hotValue() any    { return Erase(h.Value()) }
func (h *HotFlow[T]) hotReplay() []any { return WidenList[any](h.ReplayCache()) }
func (h *HotFlow[T]) hotFlow(actions []subscriptionAction[any]) Flow[any] {
	for _, action := range actions {
		h = OnSubscription(h, func(c context.Context, emit func(context.Context, T)) {
			action(c, AdaptFlowCollector[any](emit))
		})
	}
	return WidenFlow[any](h.AsFlow())
}
func (h *HotFlow[T]) hotEmit(ctx context.Context, raw any) { h.Emit(ctx, hotItem[T](raw)) }
func (h *HotFlow[T]) hotTryEmit(raw any) bool              { return h.TryEmit(hotItem[T](raw)) }
func hotItem[T any](raw any) T {
	if v, ok := projectedKey[T](raw); ok {
		return v
	}
	panic(NewClassCastException(Ptr("Incompatible flow element"), nil))
}
func (h *HotFlow[T]) hotUpdate(expect, next any, compare bool) bool {
	if compare {
		item, ok := projectedKey[T](expect)
		if !ok {
			return false
		}
		return h.CompareAndSet(item, hotItem[T](next))
	}
	h.SetValue(hotItem[T](next))
	return true
}

// A projection changes the static type, never the identity of its source.
// Operations are delegated without another buffer or a collector coroutine.
func ProjectHotFlow[T any](src any) *HotFlow[T] {
	if isNilValue(src) {
		return nil
	}
	if same, ok := src.(*HotFlow[T]); ok {
		return same
	}
	original := unprojected(src)
	if same, ok := original.(*HotFlow[T]); ok {
		return same
	}
	if access, ok := original.(hotAccess); ok {
		return &HotFlow[T]{projected: access}
	}
	castFail(src, "kotlinx.coroutines.flow.SharedFlow")
	return nil
}

func (h *HotFlow[T]) projectedFlow(actions []subscriptionAction[T]) Flow[T] {
	converted := make([]subscriptionAction[any], len(actions))
	for i, action := range actions {
		converted[i] = func(ctx context.Context, emit func(context.Context, any)) {
			action(ctx, AdaptFlowCollector[T](emit))
		}
	}
	return WidenFlow[T](h.projected.hotFlow(converted))
}

type flowAccess interface{ KgoFlowView() Flow[any] }
type collectorAccess interface{ KgoEmit(context.Context, any) }

func (f Flow[T]) KgoFlowView() Flow[any]     { return WidenFlow[any](f) }
func (h *HotFlow[T]) KgoFlowView() Flow[any] { return WidenFlow[any](h.AsFlow()) }

func IsFlowType(value any, kind string, nullable bool) bool {
	if isNilValue(value) {
		return nullable
	}
	v := unprojected(value)
	h, hot := v.(hotAccess)
	if hot {
		state, mutable := h.hotKind()
		switch kind {
		case "Flow", "SharedFlow":
			return true
		case "StateFlow":
			return state
		case "MutableSharedFlow", "FlowCollector":
			return mutable
		case "MutableStateFlow":
			return mutable && state
		}
		return false
	}
	switch kind {
	case "AbstractFlow":
		_, ok := v.(interface{ KgoAbstractFlow() })
		return ok
	case "Flow":
		_, ok := v.(flowAccess)
		return ok
	case "FlowCollector":
		_, ok := v.(collectorAccess)
		return ok
	}
	return false
}
func flowSource(v any, kind string, nullable, safe bool) any {
	if !isNilValue(v) && IsFlowType(v, kind, false) {
		return unprojected(v)
	}
	if !safe && !(nullable && isNilValue(v)) {
		castFail(v, "kotlinx.coroutines.flow."+kind)
	}
	return nil
}
func CastHotFlow[T any](value any, kind string, nullable, safe bool) *HotFlow[T] {
	return ProjectHotFlow[T](flowSource(value, kind, nullable, safe))
}
