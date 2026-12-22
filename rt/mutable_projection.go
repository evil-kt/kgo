package rt

// MutableCollection<out T> is covariant when reading, but the operations
// that do not introduce a new element (clear/remove/iterator.remove) still
// act on the original object. A read-only widened list cannot stand in here.
type mutableProjection[D, S any] struct{ source MutableCollection[S] }

func ProjectMutableCollection[D, S any](source MutableCollection[S]) MutableCollection[D] {
	if isNilValue(source) {
		return nil
	}
	return &mutableProjection[D, S]{source: source}
}

func (v *mutableProjection[D, S]) viewSource() any { return v.source }
func (v *mutableProjection[D, S]) Len() int        { return v.source.Len() }
func (v *mutableProjection[D, S]) Values() []D     { return WidenList[D](v.source.Values()) }
func (v *mutableProjection[D, S]) Iterator() Iterator[D] {
	return WidenIterator[D](v.source.Iterator())
}
func (v *mutableProjection[D, S]) Contains(x D) bool {
	item, ok := projectedElement[S](v.source, x)
	return ok && v.source.Contains(item)
}
func (v *mutableProjection[D, S]) Remove(x D) bool { return ProjectedRemoveElement[S](v.source, x) }
func (v *mutableProjection[D, S]) Clear()          { v.source.Clear() }
func (v *mutableProjection[D, S]) Add(x D) bool {
	item, ok := projectedKey[S](x)
	if !ok {
		panic(NewClassCastException(Ptr("Incompatible collection element"), nil))
	}
	return v.source.Add(item)
}
func (v *mutableProjection[D, S]) collectionCursor(index int) *Cursor[D] {
	return WidenCursor[D](ListCursor[S](v.source, index))
}

// An "in T" projection reads as Any?. Unwrap a previous projection before
// adapting a cursor, preserving removals and the original fail-fast checks.
func (v *mutableProjection[D, S]) anyCursor(index int) *Cursor[any] {
	return ListCursor[any](v.source, index)
}
func (v *mutableProjection[D, S]) erasedIterator() Iterator[any] {
	return IteratorOf[any](v.source)
}
func (l *KList[T]) anyCursor(index int) *Cursor[any] {
	return WidenCursor[any](l.collectionCursor(index))
}
func (c *AbstractCollection[T]) anyCursor(index int) *Cursor[any] {
	return WidenCursor[any](c.collectionCursor(index))
}
func (s *HashSet[T]) anyCursor(index int) *Cursor[any] {
	return WidenCursor[any](s.collectionCursor(index))
}
func (v *valueView[K, V]) anyCursor(index int) *Cursor[any] {
	return WidenCursor[any](v.collectionCursor(index))
}
func (d *Deque[T]) anyCursor(index int) *Cursor[any] {
	return WidenCursor[any](ListCursor[T](d, index))
}
