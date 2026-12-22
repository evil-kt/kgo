package rt

// IterableFactory calls the Kotlin factory once per traversal.
type IterableFactory[T any] func() Iterator[T]

func (f IterableFactory[T]) Iterator() Iterator[T] { return f() }

type indexedIterator[T any] struct {
	inner Iterator[T]
	index int
}

func (i *indexedIterator[T]) HasNext() bool { return i.inner.HasNext() }
func (i *indexedIterator[T]) Next() IndexedValue[T] {
	if i.index > 2147483647 {
		panic(NewArithmeticException(Ptr("Index overflow has happened."), nil))
	}
	item := IndexedValue[T]{Index: i.index, Value: i.inner.Next()}
	i.index++
	return item
}
func IndexIterator[T any](i Iterator[T]) Iterator[IndexedValue[T]] {
	return &indexedIterator[T]{inner: i}
}
func IndexIterable[T any](value any) Iterable[IndexedValue[T]] {
	return IterableFactory[IndexedValue[T]](func() Iterator[IndexedValue[T]] { return IndexIterator(IteratorOf[T](value)) })
}

type indexPayload interface{ indexPayload() (int, any) }

func (v IndexedValue[T]) indexPayload() (int, any) { return v.Index, Widen[any](v.Value) }
func (v IndexedValue[T]) Equals(other any) bool {
	o, ok := other.(indexPayload)
	if !ok || isNilValue(o) {
		return false
	}
	index, item := o.indexPayload()
	return v.Index == index && ObjectEquals(Widen[any](v.Value), item)
}
func (v IndexedValue[T]) HashCode() int { return HashCombine(v.Index, ObjectHash(v.Value)) }

func IndexArray[T any](items []T) Iterable[IndexedValue[T]] {
	return IndexIterable[T](items)
}
