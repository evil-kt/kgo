package rt

import "slices"

// Cursor tracks the last returned index separately from the next index.
// remove/set require a successful next or previous since the last add/remove.
type cursorPosition struct {
	readOnly      bool
	bidirectional bool
	index, last   int
	expected      uint64
}
type Cursor[T any] struct {
	*cursorPosition
	original any
	version  func() uint64
	size     func() int
	read     func(int) T
	replace  func(int, T)
	insert   func(int, T)
	remove   func(int)
}

func ListCursor[T any](source any, index int) *Cursor[T] {
	it := &Cursor[T]{cursorPosition: &cursorPosition{index: index, last: -1}}
	switch a := source.(type) {
	case *ptrIterable[T]:
		return ListCursor[T](a.p, index)
	case *[]T:
		it.size = func() int { return len(*a) }
		it.read = func(i int) T { return (*a)[i] }
		it.replace = func(i int, x T) { (*a)[i] = x }
		it.insert = func(i int, x T) { *a = slices.Insert(*a, i, x) }
		it.remove = func(i int) { *a = slices.Delete(*a, i, i+1) }
	case *Deque[T]:
		it.version = a.Revision
		it.expected = a.Revision()
		it.size = a.Len
		it.read = a.Get
		it.replace = func(i int, x T) { a.Set(i, x) }
		it.insert = a.Insert
		it.remove = func(i int) { a.RemoveAt(i) }
	case interface{ collectionCursor(int) *Cursor[T] }:
		return a.collectionCursor(index)
	case interface{ anyCursor(int) *Cursor[any] }:
		// A consumer projection can have a narrower write type than
		// its read type. Its iterator must see every original element.
		return WidenCursor[T](a.anyCursor(index))
	case MutableCollection[T]:
		items := a.Values()
		it.size = func() int { return len(items) }
		it.read = func(i int) T { return items[i] }
		it.remove = func(i int) { a.Remove(items[i]); items = slices.Delete(items, i, i+1) }
	default:
		values := CollectionOf[T](source).Values()
		it.size = func() int { return len(values) }
		it.read = func(i int) T { return values[i] }
	}
	if index < 0 || index > it.size() {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return it
}
func mapCursor[K, V, E any](m *HashMap[K, V], keys []K, index int, read func(K) E) *Cursor[E] {
	checkListIndex(index, len(keys), true)
	return &Cursor[E]{cursorPosition: &cursorPosition{index: index, last: -1, expected: m.changeNumber()},
		version: m.changeNumber,
		size:    func() int { return len(keys) },
		read:    func(i int) E { return read(keys[i]) },
		remove:  func(i int) { m.Remove(keys[i]); keys = slices.Delete(keys, i, i+1) },
	}
}
func (v *valueView[K, V]) collectionCursor(index int) *Cursor[V] {
	return mapCursor(v.m, v.m.Keys().Values(), index, v.m.GetValue)
}
func (s *HashSet[T]) changeNumber() uint64 {
	if s.view != nil && s.view.revision != nil {
		return s.view.revision()
	}
	return s.m.changeNumber()
}
func (s *HashSet[T]) collectionCursor(index int) *Cursor[T] {
	if s.view != nil && s.view.cursor != nil {
		return s.view.cursor(index)
	}
	items := s.Values()
	checkListIndex(index, len(items), true)
	return &Cursor[T]{cursorPosition: &cursorPosition{index: index, last: -1, expected: s.changeNumber()},
		version: s.changeNumber,
		size:    func() int { return len(items) },
		read:    func(i int) T { return items[i] },
		remove:  func(i int) { s.Remove(items[i]); items = slices.Delete(items, i, i+1) },
	}
}

func (c *Cursor[T]) checkVersion() {
	if c.version != nil && c.expected != c.version() {
		panic(NewConcurrentModificationException(nil, nil))
	}
}
func (c *Cursor[T]) advanceVersion() {
	if c.version != nil {
		c.expected = c.version()
	}
}
func (c *Cursor[T]) NextIndex() int     { return c.index }
func (c *Cursor[T]) PreviousIndex() int { return c.index - 1 }
func (c *Cursor[T]) HasNext() bool      { return c.index < c.size() }
func (c *Cursor[T]) HasPrevious() bool  { return c.index > 0 }
func (c *Cursor[T]) Next() T {
	c.checkVersion()
	if !c.HasNext() {
		panic(NewNoSuchElementException(nil, nil))
	}
	c.last = c.index
	c.index++
	return c.read(c.last)
}
func (c *Cursor[T]) Previous() T {
	c.checkVersion()
	if !c.HasPrevious() {
		panic(NewNoSuchElementException(nil, nil))
	}
	c.index--
	c.last = c.index
	return c.read(c.last)
}
func (c *Cursor[T]) Add(x T) {
	c.checkVersion()
	if c.insert == nil {
		panic(NewUnsupportedOperationException(nil, nil))
	}
	c.insert(c.index, x)
	c.advanceVersion()
	c.index++
	c.last = -1
}
func (c *Cursor[T]) Remove() {
	c.checkVersion()
	if c.remove == nil {
		panic(NewUnsupportedOperationException(nil, nil))
	}
	if c.last < 0 {
		panic(NewIllegalStateException(nil, nil))
	}
	c.remove(c.last)
	c.advanceVersion()
	if c.last < c.index {
		c.index--
	}
	c.last = -1
}
func (c *Cursor[T]) Set(x T) {
	c.checkVersion()
	if c.replace == nil {
		panic(NewUnsupportedOperationException(nil, nil))
	}
	if c.last < 0 {
		panic(NewIllegalStateException(nil, nil))
	}
	c.replace(c.last, x)
}
