package rt

import "context"

// DeepRecursiveFunction shares the continuation trampoline with suspend fun.
// Only the outer invoke waits for a result. Child calls link heap frames,
// including calls to a different DeepRecursiveFunction.
type DeepRecursive[T, R any] struct {
	block func(context.Context, *DeepRecursive[T, R], T) R
}

func NewDeepRecursive[T, R any](block func(context.Context, *DeepRecursive[T, R], T) R) *DeepRecursive[T, R] {
	return &DeepRecursive[T, R]{block: block}
}
func NewDeepRecursiveUnit[T any](block func(context.Context, *DeepRecursive[T, struct{}], T)) *DeepRecursive[T, struct{}] {
	return NewDeepRecursive(func(ctx context.Context, s *DeepRecursive[T, struct{}], v T) struct{} {
		block(ctx, s, v)
		return struct{}{}
	})
}
func (d *DeepRecursive[T, R]) Invoke(value T) R { return d.Step(context.Background(), value) }
func (d *DeepRecursive[T, R]) Step(ctx context.Context, value T) R {
	return Machine[R](ctx, func(f *Frame) {
		result := d.block(f, d, value)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, result)) })
	})
}
