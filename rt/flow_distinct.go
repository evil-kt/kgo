package rt

import "context"

// A user flow {} builder checks the job on every emission. The ordinary
// asFlow and transform implementations may forward synchronously until
// an explicit cancellation point or a cancellable() boundary.
type checkedFlow[T any] struct {
	collect Flow[T]
	block   func(context.Context, CollectorRef[T])
}

func (*checkedFlow[T]) KgoAbstractFlow()         {}
func (f *checkedFlow[T]) KgoFlow() Flow[T]       { return f.collect }
func (f *checkedFlow[T]) KgoFlowView() Flow[any] { return WidenFlow[any](f.collect) }

func (f *checkedFlow[T]) KgoCollectSafely() AbstractFlowBody {
	return AbstractBodyOf(f.block)
}

func CheckedFlow[T any](block func(context.Context, CollectorRef[T])) FlowRef[T] {
	return &checkedFlow[T]{collect: NewFlowRef(block), block: block}
}

type cancellableFlow[T any] struct{ source FlowRef[T] }

func (f *cancellableFlow[T]) KgoFlowView() Flow[any] { return WidenFlow[any](f.KgoFlow()) }
func (f *cancellableFlow[T]) KgoFlow() Flow[T] {
	return func(ctx context.Context, emit func(context.Context, T)) {
		f.source.KgoFlow()(ctx, func(c context.Context, item T) {
			ThrowIfCancelled(c)
			emit(c, item)
		})
	}
}
func (*cancellableFlow[T]) cancellable() {}

func CancellableFlow[T any](source FlowRef[T]) FlowRef[T] {
	switch unprojected(source).(type) {
	case hotAccess, interface{ KgoAbstractFlow() }, interface{ cancellable() }:
		return source
	default:
		return &cancellableFlow[T]{source}
	}
}

// Adjacent distinct operations fuse only when both the selector and
// equivalence predicate are the same objects. The last key is owned by
// the collection callback, never shared between separate collectors.
type distinctFlow[T any] struct {
	collect              Flow[T]
	selector, comparison any
}

func (f *distinctFlow[T]) KgoFlow() Flow[T]              { return f.collect }
func (f *distinctFlow[T]) KgoFlowView() Flow[any]        { return WidenFlow[any](f.collect) }
func (f *distinctFlow[T]) distinctFunctions() (any, any) { return f.selector, f.comparison }

func reuseDistinct(source any, selector, comparison any) bool {
	value := unprojected(source)
	if current, ok := value.(interface{ distinctFunctions() (any, any) }); ok {
		key, same := current.distinctFunctions()
		return SameReference(key, selector) && SameReference(same, comparison)
	}
	if current, ok := value.(hotAccess); ok && selector == nil && comparison == nil {
		state, _ := current.hotKind()
		return state
	}
	return false
}
func DistinctRef[T any](source FlowRef[T]) FlowRef[T] {
	if reuseDistinct(source, nil, nil) {
		return source
	}
	return &distinctFlow[T]{collect: DistinctFlow(source.KgoFlow(), Erase[T], ObjectEquals)}
}
func DistinctWithRef[T any](source FlowRef[T], same func(T, T) bool) FlowRef[T] {
	if reuseDistinct(source, nil, same) {
		return source
	}
	identity := func(v T) T { return v }
	return &distinctFlow[T]{collect: DistinctFlow(source.KgoFlow(), identity, same), comparison: same}
}
func DistinctByRef[T, K any](source FlowRef[T], selector any) FlowRef[T] {
	if reuseDistinct(source, selector, nil) {
		return source
	}
	// Kotlin Unit and Nothing functions have no Go result.
	key, ok := selector.(func(T) K)
	if !ok {
		action := selector.(func(T))
		key = func(value T) K { action(value); var zero K; return zero }
	}
	same := func(a, b K) bool { return ObjectEquals(a, b) }
	return &distinctFlow[T]{collect: DistinctFlow(source.KgoFlow(), key, same), selector: selector}
}
