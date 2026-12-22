package rt

// Both open and closed ranges can share the same native type. A range
// view preserves their declared Kotlin interfaces. Keep access lazy: a
// user getter may have side effects or throw at the exclusive upper bound.
type RangeView struct {
	source                 any
	first, last, exclusive func() any
	empty                  func() bool
	contains               func(any) bool
	less                   func(any, any) bool
}
type rangeAccess interface{ KgoRangeView() *RangeView }

func ClosedView[T any](source ClosedRange[T]) *RangeView {
	return &RangeView{source: source,
		first:    func() any { return Erase(source.StartValue()) },
		last:     func() any { return Erase(source.EndInclusive()) },
		empty:    source.Empty,
		contains: func(value any) bool { return source.Contains(Widen[T](value)) },
	}
}

func OpenView[T any](source OpenEndRange[T]) *RangeView {
	return &RangeView{source: source,
		first:     func() any { return Erase(source.StartValue()) },
		exclusive: func() any { return Erase(source.Exclusive()) },
		empty:     source.Empty,
		contains:  func(value any) bool { return source.Contains(Widen[T](value)) },
	}
}

func FloatingView[T any](source ClosedFloatingPointRange[T]) *RangeView {
	v := ClosedView[T](source)
	v.less = func(a, b any) bool { return source.LessThanOrEquals(Widen[T](a), Widen[T](b)) }
	return v
}

type boundedRange[T any] interface {
	ClosedRange[T]
	OpenEndRange[T]
}

func BoundedView[T any](source boundedRange[T]) *RangeView {
	v := ClosedView[T](source)
	v.exclusive = func() any { return Erase(source.Exclusive()) }
	return v
}

func (p *Progression[T, S]) KgoRangeView() *RangeView {
	if !p.rangeValue {
		return nil
	}
	return BoundedView[T](p)
}

func (p *PointProgression) KgoRangeView() *RangeView {
	if !p.plain {
		return nil
	}
	return BoundedView[CodePoint](p)
}

func (r *floatRange[T]) KgoRangeView() *RangeView {
	if r.open {
		return OpenView[T](r)
	}
	return FloatingView[T](r)
}
func (r *comparableRange[T]) KgoRangeView() *RangeView {
	if r.open {
		return OpenView[T](r)
	}
	return ClosedView[T](r)
}

func (v *RangeView) KgoRangeView() *RangeView       { return v }
func (v *RangeView) viewSource() any                { return v.source }
func (v *RangeView) StartValue() any                { return v.first() }
func (v *RangeView) EndInclusive() any              { return v.last() }
func (v *RangeView) Exclusive() any                 { return v.exclusive() }
func (v *RangeView) Empty() bool                    { return v.empty() }
func (v *RangeView) Contains(x any) bool            { return v.contains(x) }
func (v *RangeView) LessThanOrEquals(a, b any) bool { return v.less(a, b) }

func rangeView(value any, target string) *RangeView {
	r, ok := value.(rangeAccess)
	if !ok || isNilValue(value) {
		return nil
	}
	v := r.KgoRangeView()
	if v == nil {
		return nil
	}
	switch target {
	case "kotlin.ranges.ClosedRange":
		if v.last != nil {
			return v
		}
	case "kotlin.ranges.OpenEndRange":
		if v.exclusive != nil {
			return v
		}
	case "kotlin.ranges.ClosedFloatingPointRange":
		if v.less != nil {
			return v
		}
	}
	return nil
}
