package rt

import (
	"context"
	"iter"
)

// The representation boundary for native slice-based sequence operators.
func ListWindows[T any](windows iter.Seq[[]T]) iter.Seq[*KList[T]] {
	return func(yield func(*KList[T]) bool) {
		for window := range windows {
			if !yield(ListFrom(window)) {
				return
			}
		}
	}
}

// The result representation must be the same whether awaitAll completes
// synchronously or resumes from an asynchronous suspension point.
func AwaitKList[T any](ctx context.Context, items ...DeferredRef[T]) *KList[T] {
	return Machine[*KList[T]](ctx, func(f *Frame) {
		values := awaitAll[T](f, items)
		f.Then(1, func() { ReturnValue(f, ListFrom(FrameResult(f, values))) })
	})
}
func AwaitKListFrom[T any](ctx context.Context, items []DeferredRef[T]) *KList[T] {
	return AwaitKList(ctx, items...)
}
