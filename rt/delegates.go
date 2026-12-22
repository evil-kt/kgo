package rt

// The delegate interfaces preserve the declaring receiver type. The
// standard delegates accept any receiver, including a top-level nil.
type ReadOnlyProperty[T, V any] interface {
	GetValue(T, KProperty) V
}
type ReadWriteProperty[T, V any] interface {
	ReadOnlyProperty[T, V]
	SetValue(T, KProperty, V)
}
type PropertyDelegateProvider[T, D any] interface {
	ProvideDelegate(T, KProperty) D
}
type ReadOnlyFunc[T, V any] func(T, KProperty) V

func (f ReadOnlyFunc[T, V]) GetValue(owner T, p KProperty) V { return f(owner, p) }

type DelegateProviderFunc[T, D any] func(T, KProperty) D

func (f DelegateProviderFunc[T, D]) ProvideDelegate(owner T, p KProperty) D { return f(owner, p) }

type DelegateFactory struct{}

var Delegates = &DelegateFactory{}

type ObservableProperty[V any] struct {
	owner   any
	notNull bool
	stored  V
	ready   bool
	Before  func(KProperty, V, V) bool
	After   func(KProperty, V, V)
}

func NewUninitialized[V any]() *ObservableProperty[V] { return &ObservableProperty[V]{notNull: true} }
func NewObservable[V any](v V, before func(KProperty, V, V) bool, after func(KProperty, V, V)) *ObservableProperty[V] {
	return &ObservableProperty[V]{stored: v, ready: true, Before: before, After: after}
}
func (p *ObservableProperty[V]) GetValue(receiver any, key KProperty) V {
	if !p.ready {
		panic(NewIllegalStateException(Ptr("Property "+key.Name()+" should be initialized before get."), nil))
	}
	return p.stored
}
func (p *ObservableProperty[V]) SetValue(receiver any, key KProperty, next V) {
	previous := p.stored
	if p.Before != nil && !p.Before(key, previous, next) {
		return
	}
	p.ready = true
	p.stored = next
	if p.After != nil {
		p.After(key, previous, next)
	}
}
func (p *ObservableProperty[V]) String() string {
	if !p.ready {
		return "NotNullProperty(value not initialized yet)"
	}
	if p.notNull {
		return "NotNullProperty(value=" + ToString(p.stored) + ")"
	}
	return "ObservableProperty(value=" + ToString(p.stored) + ")"
}

// An ObservableProperty subclass keeps its original object identity when
// a parameter is statically typed as the base class.
func (p *ObservableProperty[V]) BindObservable(owner any)              { p.owner = owner }
func (p *ObservableProperty[V]) projectedSource() any                  { return p.owner }
func (p *ObservableProperty[V]) KgoObservable() *ObservableProperty[V] { return p }
func ObservableView[V any](value interface{ KgoObservable() *ObservableProperty[V] }) *ObservableProperty[V] {
	if isNilValue(value) {
		return nil
	}
	return value.KgoObservable()
}
