package rt

// Kotlin distinguishes Iterable, Iterator and Sequence nominally. Array,
// Map and Sequence also have iterator(), so a structural Go assertion on
// Iterator() erases too much information. User classes get these adapters
// only for the protocols in their supertype list. No type test calls them.
type iteratorAdapter interface{ KgoIterator() Iterator[any] }
type sequenceAdapter interface{ KgoSequenceIterator() Iterator[any] }
type iterableAdapter interface{ KgoIterableIterator() Iterator[any] }
type cursorAdapter interface {
	mutableCursor() bool
	listIterator() bool
	erasedCursor() *Cursor[any]
}

func (s *KSequence[T]) KgoSequenceIterator() Iterator[any]    { return WidenIterator[any](s.Iterator()) }
func (s *sequenceIterable[T]) erasedIterator() Iterator[any]  { return WidenIterator[any](s.Iterator()) }
func (s IterableFactory[T]) erasedIterator() Iterator[any]    { return WidenIterator[any](s.Iterator()) }
func (s *MatchGroups) erasedIterator() Iterator[any]          { return WidenIterator[any](s.Iterator()) }
func (s *sliceIterator[T]) KgoIterator() Iterator[any]        { return WidenIterator[any](s) }
func (s *ptrIterator[T]) KgoIterator() Iterator[any]          { return WidenIterator[any](s) }
func (s *Cursor[T]) KgoIterator() Iterator[any]               { return WidenIterator[any](s) }
func (s *AbstractIterator[T]) KgoIterator() Iterator[any]     { return WidenIterator[any](s) }
func (s *dequeIterator[T]) KgoIterator() Iterator[any]        { return WidenIterator[any](s) }
func (s *indexedIterator[T]) KgoIterator() Iterator[any]      { return WidenIterator[any](s) }
func (s *sequenceCursor[T]) KgoIterator() Iterator[any]       { return WidenIterator[any](s) }
func (s *PullIterator[T]) KgoIterator() Iterator[any]         { return WidenIterator[any](s) }
func (s *SequenceScope[T]) KgoIterator() Iterator[any]        { return WidenIterator[any](s) }
func (s *progressionIter[T, S]) KgoIterator() Iterator[any]   { return WidenIterator[any](s) }
func (s *PointIterator) KgoIterator() Iterator[any]           { return WidenIterator[any](s) }
func (s *pointRangeIterator) KgoIterator() Iterator[any]      { return WidenIterator[any](s) }
func (s *readEntryIterator[K, V]) KgoIterator() Iterator[any] { return WidenIterator[any](s) }

func (c *Cursor[T]) mutableCursor() bool        { return !c.readOnly }
func (c *Cursor[T]) listIterator() bool         { return c.bidirectional }
func (c *Cursor[T]) erasedCursor() *Cursor[any] { return WidenCursor[any](c) }
func ListIteratorAt[T any](source any, index int) *Cursor[T] {
	c := ListCursor[T](source, index)
	c.bidirectional = true
	return c
}

func IsIterationType(value any, kind string, nullable bool) bool {
	if isNilValue(value) {
		return nullable
	}
	value = unOpt(value)
	switch kind {
	case "Iterable":
		if _, ok := value.(iterableAdapter); ok {
			return true
		}
		if _, ok := value.(iterableView); ok {
			return true
		}
	case "Sequence":
		_, ok := value.(sequenceAdapter)
		return ok
	case "Iterator":
		_, ok := value.(iteratorAdapter)
		return ok
	case "ListIterator", "MutableListIterator", "MutableIterator":
		c, ok := value.(cursorAdapter)
		return ok && (kind == "ListIterator" || c.mutableCursor()) && (kind == "MutableIterator" || c.listIterator())
	}
	return IsCollectionType(value, kind, false)
}

func iterationSource(v any, kind string, nullable, safe bool) any {
	if !isNilValue(v) && IsIterationType(v, kind, false) {
		return unOpt(v)
	}
	if !safe && !(nullable && isNilValue(v)) {
		pkg := "kotlin.collections."
		if kind == "Sequence" {
			pkg = "kotlin.sequences."
		}
		castFail(v, pkg+kind)
	}
	return nil
}

type iterableProjection[T any] struct{ source any }

func (p *iterableProjection[T]) viewSource() any { return p.source }
func (p *iterableProjection[T]) Iterator() Iterator[T] {
	if v, ok := p.source.(iterableAdapter); ok {
		return WidenIterator[T](v.KgoIterableIterator())
	}
	return IteratorOf[T](p.source)
}

func CastIterable[T any](value any, kind string, nullable, safe bool) Iterable[T] {
	v := iterationSource(value, kind, nullable, safe)
	if v == nil {
		return nil
	}
	if same, ok := v.(Iterable[T]); ok {
		return same
	}
	return &iterableProjection[T]{v}
}
func CastCollection[T any](value any, kind string, nullable, safe bool) Collection[T] {
	return CollectionOf[T](iterationSource(value, kind, nullable, safe))
}

type mutableAccess interface{ erasedMutable() MutableCollection[any] }

func (c *AbstractCollection[T]) erasedMutable() MutableCollection[any] {
	return ProjectMutableCollection[any](c)
}
func (c *valueView[K, V]) erasedMutable() MutableCollection[any] {
	return ProjectMutableCollection[any](c)
}

func CastMutableCollection[T any](value any, kind string, nullable, safe bool) MutableCollection[T] {
	v := iterationSource(value, kind, nullable, safe)
	if v == nil {
		return nil
	}
	if same, ok := v.(MutableCollection[T]); ok {
		return same
	}
	if IsCollectionType(v, "MutableList", false) {
		return CastKList[T](v, "MutableList", false, false)
	}
	if IsCollectionType(v, "MutableSet", false) {
		return ProjectSet[T](v, false, false)
	}
	if projected, ok := v.(mutableAccess); ok {
		return ProjectMutableCollection[T](projected.erasedMutable())
	}
	if !safe {
		castFail(v, "kotlin.collections."+kind)
	}
	return nil
}

func CastIterator[T any](value any, kind string, nullable, safe bool) Iterator[T] {
	v := iterationSource(value, kind, nullable, safe)
	if v == nil {
		return nil
	}
	if same, ok := v.(Iterator[T]); ok {
		return same
	}
	return WidenIterator[T](v.(iteratorAdapter).KgoIterator())
}
func CastCursor[T any](value any, kind string, nullable, safe bool) *Cursor[T] {
	v := iterationSource(value, kind, nullable, safe)
	if v == nil {
		return nil
	}
	if same, ok := v.(*Cursor[T]); ok {
		return same
	}
	return WidenCursor[T](v.(cursorAdapter).erasedCursor())
}
func CastSequence[T any](value any, kind string, nullable, safe bool) *KSequence[T] {
	v := iterationSource(value, kind, nullable, safe)
	if v == nil {
		return nil
	}
	if same, ok := v.(*KSequence[T]); ok {
		return same
	}
	original := unprojected(v)
	if same, ok := original.(*KSequence[T]); ok {
		return same
	}
	source := v.(sequenceAdapter)
	// Defer opening until the consumer requests an iterator. In particular
	// a cast cannot consume the right to traverse a single-use sequence.
	out := KSequenceFromFactory(func() Iterator[T] { return WidenIterator[T](source.KgoSequenceIterator()) })
	out.original = original
	return out
}
