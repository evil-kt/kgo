package rt

import "iter"

// AbstractIterator defers computation until the first read. Re-entering a
// failing computation is an error. A nil element and the end marker differ.
type AbstractIterator[T any] struct {
	Compute func()
	state   int
	value   T
}

const (
	iteratorUnknown = iota
	iteratorReady
	iteratorDone
	iteratorFailed
)

func (it *AbstractIterator[T]) SetNext(value T) {
	it.state, it.value = iteratorReady, value
}
func (it *AbstractIterator[T]) Done() { it.state = iteratorDone }
func (it *AbstractIterator[T]) HasNext() bool {
	switch it.state {
	case iteratorUnknown:
		it.state = iteratorFailed
		it.Compute()
	case iteratorFailed:
		panic(NewIllegalArgumentException(Ptr("hasNext called when the iterator is in the FAILED state."), nil))
	}
	return it.state == iteratorReady
}
func (it *AbstractIterator[T]) Next() T {
	if !it.HasNext() {
		panic(NewNoSuchElementException(nil, nil))
	}
	result := it.value
	var zero T
	it.state, it.value = iteratorUnknown, zero
	return result
}
func NewAbstractIterator[T any](compute func()) *AbstractIterator[T] {
	return &AbstractIterator[T]{Compute: compute}
}

func readOnlyCollection() {
	panic(NewUnsupportedOperationException(Ptr("Operation is not supported for read-only collection"), nil))
}

// Custom lists need to implement just the abstract members. All standard
// operations, reverse and sub-list views go through these callbacks.
type listCallbacks[T any] struct {
	methods *CollectionMethods[T]
	size    func() int
	get     func(int) T
	set     func(int, T) T
	insert  func(int, T)
	remove  func(int) T
	version uint64
}

func NewAbstractList[T any](size func() int, get func(int) T, set func(int, T) T, insert func(int, T), remove func(int) T, methods ...CollectionMethods[T]) *KList[T] {
	return &KList[T]{backing: &listCallbacks[T]{optionalMethods(methods), size, get, set, insert, remove, 0}}
}
func (f *listCallbacks[T]) Len() int    { return f.size() }
func (f *listCallbacks[T]) Get(i int) T { return f.get(i) }
func (f *listCallbacks[T]) Set(i int, v T) T {
	if f.set == nil {
		readOnlyCollection()
	}
	return f.set(i, v)
}
func (f *listCallbacks[T]) Insert(i int, v T) {
	if f.insert == nil {
		readOnlyCollection()
	}
	f.insert(i, v)
	f.version++
}
func (f *listCallbacks[T]) RemoveAt(i int) T {
	if f.remove == nil {
		readOnlyCollection()
	}
	v := f.remove(i)
	f.version++
	return v
}
func (f *listCallbacks[T]) Revision() uint64 { return f.version }

type AbstractCollection[T any] struct {
	methods *CollectionMethods[T]
	size    func() int
	each    func() Iterator[T]
	mutate  func() *Cursor[T]
	add     func(T) bool
}

func NewAbstractCollection[T any](size func() int, each func() Iterator[T], mutate func() *Cursor[T], add func(T) bool, methods ...CollectionMethods[T]) *AbstractCollection[T] {
	return &AbstractCollection[T]{optionalMethods(methods), size, each, mutate, add}
}
func (c *AbstractCollection[T]) Len() int    { return c.size() }
func (c *AbstractCollection[T]) Empty() bool { return c.size() == 0 }
func (c *AbstractCollection[T]) Iterator() Iterator[T] {
	if c.each != nil {
		return c.each()
	}
	return c.mutate()
}
func (c *AbstractCollection[T]) Values() []T {
	out := make([]T, 0, c.Len())
	for it := c.Iterator(); it.HasNext(); {
		out = append(out, it.Next())
	}
	return out
}
func (c *AbstractCollection[T]) String() string { return CollectionText(c.Values()) }
func (c *AbstractCollection[T]) Contains(x T) bool {
	if c.methods != nil && c.methods.Contains != nil {
		return c.methods.Contains(x)
	}
	for it := c.Iterator(); it.HasNext(); {
		if Equals(it.Next(), x) {
			return true
		}
	}
	return false
}
func (c *AbstractCollection[T]) Add(v T) bool {
	if c.add == nil {
		readOnlyCollection()
	}
	return c.add(v)
}

// The embedded abstract collection exposes the user's mutable iterator
// even if a class declares its own Iterator method with a concrete return.
func (c *AbstractCollection[T]) collectionCursor(index int) *Cursor[T] {
	if c.mutate == nil {
		return ListCursor[T](c.Values(), index)
	}
	cursor := c.mutate()
	checkListIndex(index, c.Len(), true)
	for range index {
		cursor.Next()
	}
	cursor.last = -1
	return cursor
}

func (c *AbstractCollection[T]) Remove(v T) bool {
	if c.mutate == nil {
		readOnlyCollection()
	}
	for it := c.mutate(); it.HasNext(); {
		if Equals(it.Next(), v) {
			it.Remove()
			return true
		}
	}
	return false
}
func (c *AbstractCollection[T]) Clear() {
	if c.mutate == nil {
		readOnlyCollection()
	}
	for it := c.mutate(); it.HasNext(); {
		it.Next()
		it.Remove()
	}
}
func NewAbstractSet[T any](size func() int, each func() Iterator[T], mutate func() *Cursor[T], add func(T) bool, methods ...CollectionMethods[T]) *HashSet[T] {
	c := NewAbstractCollection(size, each, mutate, add, methods...)
	return &HashSet[T]{view: &setView[T]{methods: c.methods, size: size, add: add, contains: c.Contains, remove: c.Remove, clear: c.Clear,
		all: func(yield func(T) bool) {
			for it := c.Iterator(); it.HasNext(); {
				if !yield(it.Next()) {
					break
				}
			}
		},
	}}
}

// The entries supplied by a user map are the storage. Never copy them into
// a second table: changes to either the entry collection or the map must
// remain visible, including changes made by the user implementation.
type abstractEntries[K, V any] struct {
	methods *MapMethods[K, V]
	entries func() *HashSet[Entry[K, V]]
	read    func() *HashSet[ReadEntry[K, V]]
	mutable func() *HashSet[*MutableEntry[K, V]]
	write   func(K, V)
}

func NewAbstractMap[K, V any](entries func() *HashSet[Entry[K, V]], methods ...MapMethods[K, V]) *HashMap[K, V] {
	return &HashMap[K, V]{native: &abstractEntries[K, V]{methods: optionalMethods(methods), entries: entries}}
}
func NewMutableMapBase[K, V, R any](entries func() *HashSet[*MutableEntry[K, V]], put func(K, V) R, methods ...MapMethods[K, V]) *HashMap[K, V] {
	return &HashMap[K, V]{native: &abstractEntries[K, V]{methods: optionalMethods(methods), mutable: entries, write: func(k K, v V) { put(k, v) }}}
}
func (a *abstractEntries[K, V]) visit() iter.Seq2[K, V] {
	return func(yield func(K, V) bool) {
		if a.mutable != nil {
			for e := range a.mutable().All() {
				if !yield(e.CurrentKey(), e.Current()) {
					return
				}
			}
		} else if a.read != nil {
			for e := range a.read().All() {
				if !yield(e.CurrentKey(), e.Current()) {
					return
				}
			}
		} else {
			for e := range a.entries().All() {
				if !yield(e.Key, e.Value) {
					return
				}
			}
		}
	}
}
func (a *abstractEntries[K, V]) size() int {
	if a.mutable != nil {
		return a.mutable().Len()
	}
	if a.read != nil {
		return a.read().Len()
	}
	return a.entries().Len()
}
func (a *abstractEntries[K, V]) get(key K) (V, bool) {
	for k, v := range a.visit() {
		if Equals(key, k) {
			return v, true
		}
	}
	var zero V
	return zero, false
}
func (a *abstractEntries[K, V]) put(k K, v V) {
	if a.write == nil {
		readOnlyCollection()
	}
	a.write(k, v)
}
func (a *abstractEntries[K, V]) remove(key K) bool {
	if a.mutable == nil {
		readOnlyCollection()
	}
	entries := a.mutable()
	for e := range entries.All() {
		if Equals(key, e.CurrentKey()) {
			return entries.Remove(e)
		}
	}
	return false
}
func (a *abstractEntries[K, V]) clear() {
	if a.mutable == nil {
		readOnlyCollection()
	}
	a.mutable().Clear()
}

// ownOrder avoids recursively instantiating HashSet<Entry<...>> from every
// HashMap specialization. The provider owns the sequence of keys.
func (*abstractEntries[K, V]) ownOrder() {}
