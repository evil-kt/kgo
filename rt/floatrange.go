package rt

// Floating ranges use IEEE comparisons. A total-order Comparable check
// treats NaN as larger than finite values and would incorrectly include it.
type ClosedFloatingPointRange[T any] interface {
	ClosedRange[T]
	LessThanOrEquals(T, T) bool
}
type floatRange[T float32 | float64] struct {
	start, end T
	open       bool
}

func ClosedFloat[T float32 | float64](x, y T) ClosedFloatingPointRange[T] {
	return &floatRange[T]{x, y, false}
}
func OpenFloat[T float32 | float64](x, y T) OpenEndRange[T] { return &floatRange[T]{x, y, true} }
func (r *floatRange[T]) StartValue() T                      { return r.start }
func (r *floatRange[T]) EndInclusive() T                    { return r.end }
func (r *floatRange[T]) Exclusive() T                       { return r.end }
func (r *floatRange[T]) LessThanOrEquals(x, y T) bool       { return x <= y }
func (r *floatRange[T]) Empty() bool {
	if r.open {
		return !(r.start < r.end)
	}
	return !(r.start <= r.end)
}
func (r *floatRange[T]) Contains(v T) bool {
	if r.open {
		return v >= r.start && v < r.end
	}
	return v >= r.start && v <= r.end
}
func (r *floatRange[T]) Equals(o any) bool {
	other, ok := o.(*floatRange[T])
	return ok && other != nil && r.open == other.open && (r.Empty() && other.Empty() || other.start == r.start && other.end == r.end)
}
func (r *floatRange[T]) HashCode() int {
	if r.Empty() {
		return -1
	}
	return HashCombine(HashCode(r.start), HashCode(r.end))
}
func (r *floatRange[T]) String() string {
	sep := ".."
	if r.open {
		sep = "..<"
	}
	return ToString(r.start) + sep + ToString(r.end)
}
