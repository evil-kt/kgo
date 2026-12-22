package rt

import "slices"

// Kotlin Collection<T> has no single slice representation. A list, set,
// deque and map value view all expose iteration, size and membership.
type Collection[T any] interface {
	Iterable[T]
	Len() int
	Contains(T) bool
	Values() []T
}
type MutableCollection[T any] interface {
	Collection[T]
	Add(T) bool
	Remove(T) bool
	Clear()
}

func (s SliceIterable[T]) Len() int          { return len(s) }
func (s SliceIterable[T]) Contains(x T) bool { return ListContains([]T(s), x) }
func (s SliceIterable[T]) Values() []T       { return []T(s) }
func (p *ptrIterable[T]) Len() int           { return len(*p.p) }
func (p *ptrIterable[T]) Contains(x T) bool  { return ListContains(*p.p, x) }
func (p *ptrIterable[T]) Values() []T        { return *p.p }
func (p *ptrIterable[T]) Add(v T) bool       { *p.p = append(*p.p, v); return true }
func (p *ptrIterable[T]) Remove(v T) bool {
	i := ListIndexOf(*p.p, v)
	if i < 0 {
		return false
	}
	*p.p = slices.Delete(*p.p, i, i+1)
	return true
}
func (p *ptrIterable[T]) Clear()        { clear(*p.p); *p.p = (*p.p)[:0] }
func (s *HashSet[T]) Contains(x T) bool { return s.Has(x) }

// CollectionOf is used at a Kotlin abstraction boundary. The mutable list
// case wraps its slice header so a later append through an alias is visible.
func CollectionOf[T any](source any) Collection[T] {
	if isNilValue(source) {
		return nil
	}
	switch items := source.(type) {
	case Collection[T]:
		return items
	case []T:
		return SliceIterable[T](items)
	case *[]T:
		return &ptrIterable[T]{p: items}
	}
	return &convertedCollection[T]{source: source}
}

func MutableCollectionOf[T any](source any) MutableCollection[T] {
	if isNilValue(source) {
		return nil
	}
	switch items := source.(type) {
	case MutableCollection[T]:
		return items
	case *[]T:
		return &ptrIterable[T]{p: items}
	}
	panic(NewClassCastException(Ptr("Expected a mutable collection"), nil))
}

// A widened read-only collection remains live. Conversion happens while
// reading elements (e.g. Collection<Derived> used as Collection<Base>).
type convertedCollection[T any] struct {
	source   any
	iterator func() Iterator[T]
}

func (c *convertedCollection[T]) Iterator() Iterator[T] {
	if c.iterator != nil {
		return c.iterator()
	}
	return IteratorOf[T](c.source)
}
func (c *convertedCollection[T]) erasedIterator() Iterator[any] {
	return WidenIterator[any](c.Iterator())
}
func (c *convertedCollection[T]) Values() []T {
	var out = []T{}
	it := c.Iterator()
	for it.HasNext() {
		out = append(out, it.Next())
	}
	return out
}
func (c *convertedCollection[T]) Len() int {
	if v, ok := c.source.(interface{ Len() int }); ok {
		return v.Len()
	}
	if v, ok := collectionOf(c.source); ok {
		return v.Len()
	}
	return len(c.Values())
}
func (c *convertedCollection[T]) Contains(item T) bool {
	for it := c.Iterator(); it.HasNext(); {
		if Equals(it.Next(), item) {
			return true
		}
	}
	return false
}
func (c *convertedCollection[T]) String() string  { return CollectionText(c.source) }
func (c *convertedCollection[T]) viewSource() any { return c.source }

type valueView[K, V any] struct{ m *HashMap[K, V] }

func MapValuesView[K, V any](m *HashMap[K, V]) MutableCollection[V] { return &valueView[K, V]{m} }
func (v *valueView[K, V]) Len() int                                 { return v.m.Len() }
func (v *valueView[K, V]) Values() []V                              { return v.m.Values() }
func (v *valueView[K, V]) Iterator() Iterator[V]                    { return ArrayIterator(v.Values()) }
func (v *valueView[K, V]) String() string                           { return CollectionText(v.Values()) }
func (v *valueView[K, V]) Contains(x V) bool {
	for _, value := range v.m.All() {
		if v.m.backing().objectEqual(x, value) {
			return true
		}
	}
	return false
}
func (v *valueView[K, V]) Add(V) bool { panic(NewUnsupportedOperationException(nil, nil)) }
func (v *valueView[K, V]) Remove(x V) bool {
	v.checkWrite()
	for key, value := range v.m.All() {
		if v.m.backing().objectEqual(x, value) {
			return v.m.Remove(key)
		}
	}
	return false
}
func (v *valueView[K, V]) Clear() { v.m.Clear() }

var (
	_ MutableCollection[int] = (*Deque[int])(nil)
	_ MutableCollection[int] = (*HashSet[int])(nil)
	_ MutableCollection[int] = (*ptrIterable[int])(nil)
	_ MutableCollection[int] = (*valueView[string, int])(nil)
	_ Collection[int]        = SliceIterable[int](nil)
)
