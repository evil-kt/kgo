package rt

// KProperty is the erased metadata accepted by delegates. Concrete property
// references also retain typed accessors, without reflective calls.
type KProperty interface{ Name() string }
type PropertyName string

func (n PropertyName) Name() string   { return string(n) }
func (n PropertyName) String() string { return string(n) }

type Property0[V any] struct {
	PropertyName
	original any
	Get      func() V
	Set      func(V)
}
type Property1[T, V any] struct {
	PropertyName
	original any
	Get      func(T) V
	Set      func(T, V)
}
type Property2[D, E, V any] struct {
	PropertyName
	original any
	Get      func(D, E) V
	Set      func(D, E, V)
}

func NewProperty0[V any](name string, get func() V, set func(V)) *Property0[V] {
	return &Property0[V]{PropertyName: PropertyName(name), Get: get, Set: set}
}
func NewProperty1[T, V any](name string, get func(T) V, set func(T, V)) *Property1[T, V] {
	return &Property1[T, V]{PropertyName: PropertyName(name), Get: get, Set: set}
}
func NewProperty2[D, E, V any](name string, get func(D, E) V, set func(D, E, V)) *Property2[D, E, V] {
	return &Property2[D, E, V]{PropertyName: PropertyName(name), Get: get, Set: set}
}

// A projected property keeps the original accessor live. Reads adapt
// both receiver and result types while equality still sees the source.
func (p *Property0[V]) projectedSource() any       { return p.original }
func (p *Property1[T, V]) projectedSource() any    { return p.original }
func (p *Property2[D, E, V]) projectedSource() any { return p.original }

func ProjectProperty0[R, V any](p *Property0[V]) *Property0[R] {
	if p == nil {
		return nil
	}
	return &Property0[R]{PropertyName: p.PropertyName, original: unprojected(p), Get: func() R { return Widen[R](p.Get()) }}
}
func ProjectProperty1[A, R, T, V any](p *Property1[T, V]) *Property1[A, R] {
	if p == nil {
		return nil
	}
	return &Property1[A, R]{PropertyName: p.PropertyName, original: unprojected(p), Get: func(a A) R { return Widen[R](p.Get(Widen[T](a))) }}
}
func ProjectProperty2[A, B, R, D, E, V any](p *Property2[D, E, V]) *Property2[A, B, R] {
	if p == nil {
		return nil
	}
	return &Property2[A, B, R]{PropertyName: p.PropertyName, original: unprojected(p), Get: func(a A, b B) R { return Widen[R](p.Get(Widen[D](a), Widen[E](b))) }}
}
