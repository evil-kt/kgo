package rt

import "context"

// CollectorRef retains identity across a Kotlin parameter, SAM conversion,
// Flow.collect and Any. Runtime operators receive the Emit method only at
// their final invocation boundary.
type CollectorRef[T any] interface {
	collectorAccess
	Emit(context.Context, T)
}

type CollectorFunc[T any] func(context.Context, T)

func (f CollectorFunc[T]) Emit(ctx context.Context, v T)      { f(ctx, v) }
func (f CollectorFunc[T]) KgoEmit(ctx context.Context, v any) { f(ctx, Widen[T](v)) }
func (f CollectorFunc[T]) Equals(other any) bool              { return SameReference(f, other) }
func (h *HotFlow[T]) KgoEmit(ctx context.Context, v any)      { h.hotEmit(ctx, v) }

type projectedCollector[T any] struct{ collectorAccess }

func (c *projectedCollector[T]) projectedSource() any          { return c.collectorAccess }
func (c *projectedCollector[T]) Emit(ctx context.Context, v T) { c.KgoEmit(ctx, Erase(v)) }
func NarrowCollector[D, S any](sink CollectorRef[S]) CollectorRef[D] {
	if isNilValue(sink) {
		return nil
	}
	source := unprojected(sink)
	if same, ok := source.(CollectorRef[D]); ok {
		return same
	}
	return &projectedCollector[D]{source.(collectorAccess)}
}

func CastFlowCollector[T any](value any, kind string, nullable, safe bool) CollectorRef[T] {
	v := flowSource(value, kind, nullable, safe)
	if v == nil {
		return nil
	}
	if same, ok := v.(CollectorRef[T]); ok {
		return same
	}
	return &projectedCollector[T]{v.(collectorAccess)}
}

// User implementations observe the actual collector supplied by Kotlin.
// Builders additionally enforce context and exception transparency.
func CollectRef[T any](ctx context.Context, source FlowRef[T], sink CollectorRef[T]) {
	if direct, ok := source.(interface {
		Collect(context.Context, CollectorRef[T])
	}); ok {
		direct.Collect(ctx, sink)
		return
	}
	source.KgoFlow()(ctx, sink.Emit)
}

// AbstractFlow.collectSafely hands the supplied collector to the body
// directly. The generated method knows T even after a cast to AbstractFlow<*>.
type AbstractFlowBody func(context.Context, any)

func AbstractBodyOf[T any](body func(context.Context, CollectorRef[T])) AbstractFlowBody {
	return func(ctx context.Context, sink any) {
		body(ctx, CastFlowCollector[T](sink, "FlowCollector", false, false))
	}
}

func CollectSafelyRef[T any](ctx context.Context, source FlowRef[T], sink CollectorRef[T]) {
	original := unprojected(source)
	impl, ok := original.(interface{ KgoCollectSafely() AbstractFlowBody })
	if !ok {
		castFail(source, "kotlinx.coroutines.flow.AbstractFlow")
	}
	impl.KgoCollectSafely()(ctx, sink)
}

func UserFlow[T any](block func(context.Context, CollectorRef[T])) Flow[T] {
	return func(ctx context.Context, emit func(context.Context, T)) {
		block(ctx, CollectorFunc[T](emit))
	}
}
func NewFlowRef[T any](block func(context.Context, CollectorRef[T])) Flow[T] {
	return NewFlow(UserFlow(block))
}
func OnSubscriptionRef[T any](h *HotFlow[T], action func(context.Context, CollectorRef[T])) *HotFlow[T] {
	return OnSubscription(h, UserFlow(action))
}
func TransformWhileRef[T, R any](upstream Flow[T], transform func(context.Context, CollectorRef[R], T) bool) Flow[R] {
	return FlowTransformWhile(upstream, func(c context.Context, emit func(context.Context, R), v T) bool {
		return transform(c, CollectorFunc[R](emit), v)
	})
}

// A failing onCompletion collector must rethrow before touching the
// source of emitAll. The source may be empty, never emit, or have effects.
type failureCollector[T any] struct{ cause Throwable }

func (c *failureCollector[T]) Emit(context.Context, T)      { panic(c.cause) }
func (c *failureCollector[T]) KgoEmit(context.Context, any) { panic(c.cause) }
func (c *failureCollector[T]) collectorFailure() Throwable  { return c.cause }
func EnsureCollector(sink any) {
	if failed, ok := unprojected(sink).(interface{ collectorFailure() Throwable }); ok {
		panic(failed.collectorFailure())
	}
}
func CompletionFailureRef[T any](ctx context.Context, _ Flow[T], cause Throwable, action func(context.Context, CollectorRef[T], Throwable)) {
	action(ctx, &failureCollector[T]{cause}, cause)
}

// StateFlow's more specific overload keeps access to the live value
// while installing the same ordered subscription action.
func OnStateSubscription[T any](source *HotFlow[T], action func(context.Context, CollectorRef[T])) *HotFlow[T] {
	view := OnSubscriptionRef(source, action)
	view.state = true
	return view
}
