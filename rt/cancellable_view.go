package rt

// Only the original continuation knows the type its suspension slot
// expects. Erase a value supplied through a narrower reference and adapt
// it before claiming the slot. A failure is always propagated unchanged.
type cancellableAccess interface {
	sharedState() *cancellationState
	incomingValue(any) any
}

func (c *CancellableContinuation[T]) sharedState() *cancellationState { return c.cancellationState }
func (c *CancellableContinuation[T]) incomingValue(v any) any         { return Widen[T](v) }
func (c *CancellableContinuation[T]) projectedSource() any            { return c.original }
func (c *CancellableContinuation[T]) slotValue(r outcome) outcome {
	if c.original != nil && r.failure == nil {
		r.value = c.original.incomingValue(Erase(r.value))
	}
	return r
}
func (*CancellableContinuation[T]) projectElements(source any) (any, bool) {
	raw := unprojected(source)
	if same, ok := raw.(*CancellableContinuation[T]); ok {
		return same, true
	}
	original, ok := raw.(cancellableAccess)
	if !ok || isNilValue(original) {
		return nil, false
	}
	return &CancellableContinuation[T]{original.sharedState(), original}, true
}
func ProjectCancellable[T, S any](source *CancellableContinuation[S]) *CancellableContinuation[T] {
	return Widen[*CancellableContinuation[T]](source)
}
