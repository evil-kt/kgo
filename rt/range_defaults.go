package rt

// Keep property evaluation order and short circuiting for Kotlin classes
// whose start or end properties are implemented by computed getters.
func DefaultClosedContains[T any](r ClosedRange[T], x T) bool {
	return Compare(x, r.StartValue()) >= 0 && Compare(x, r.EndInclusive()) <= 0
}
func DefaultClosedEmpty[T any](r ClosedRange[T]) bool {
	return Compare(r.StartValue(), r.EndInclusive()) > 0
}
func DefaultOpenContains[T any](r OpenEndRange[T], x T) bool {
	return Compare(x, r.StartValue()) >= 0 && Compare(x, r.Exclusive()) < 0
}
func DefaultOpenEmpty[T any](r OpenEndRange[T]) bool {
	return Compare(r.StartValue(), r.Exclusive()) >= 0
}
func DefaultFloatingContains[T any](r ClosedFloatingPointRange[T], x T) bool {
	return r.LessThanOrEquals(r.StartValue(), x) && r.LessThanOrEquals(x, r.EndInclusive())
}
func DefaultFloatingEmpty[T any](r ClosedFloatingPointRange[T]) bool {
	return !r.LessThanOrEquals(r.StartValue(), r.EndInclusive())
}
