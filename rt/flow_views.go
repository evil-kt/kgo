package rt

import "context"

// Changing a static element type must not start a flow, introduce a
// coroutine or split the cancellation and exception chain.
func WidenFlow[D, S any](source Flow[S]) Flow[D] {
	if source == nil {
		return nil
	}
	return func(ctx context.Context, emit func(context.Context, D)) {
		source(ctx, func(c context.Context, item S) { emit(c, Widen[D](Erase(item))) })
	}
}
func AdaptFlowCollector[D, S any](emit func(context.Context, S)) func(context.Context, D) {
	if emit == nil {
		return nil
	}
	return func(c context.Context, item D) { emit(c, Widen[S](Erase(item))) }
}
