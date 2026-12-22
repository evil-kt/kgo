package rt

// The iterator allocates only when an IndexedValue escapes the lowering
// of a destructuring loop. Two traversals produce distinct Kotlin objects.
type indexRefIterator[T any] struct{ source Iterator[IndexedValue[T]] }

func (it *indexRefIterator[T]) HasNext() bool { return it.source.HasNext() }
func (it *indexRefIterator[T]) Next() *IndexedValue[T] {
	value := it.source.Next()
	return &value
}
func (it *indexRefIterator[T]) KgoIterator() Iterator[any] { return WidenIterator[any](it) }
func KIndexIterator[T any](source Iterator[T]) Iterator[*IndexedValue[T]] {
	return &indexRefIterator[T]{IndexIterator(source)}
}
func KIndexIterable[T any](source any) Iterable[*IndexedValue[T]] {
	return IterableFactory[*IndexedValue[T]](func() Iterator[*IndexedValue[T]] { return KIndexIterator(IteratorOf[T](source)) })
}
func KIndexArray[T any](source []T) Iterable[*IndexedValue[T]] { return KIndexIterable[T](source) }

func (*IndexedValue[T]) projectElements(source any) (any, bool) {
	item, ok := source.(indexPayload)
	if !ok || isNilValue(item) {
		return nil, false
	}
	index, value := item.indexPayload()
	result := &IndexedValue[T]{Index: index, Value: Widen[T](value)}
	if original, ok := source.(tupleObject); ok {
		return TupleView(result, original), true
	}
	return result, true
}
