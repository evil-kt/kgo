package rt

import (
	"iter"
	"slices"
)

// List and MutableList refer to the same object. Slices are still the
// storage for ordinary lists and arrays. A view forwards access by index;
// it never caches a second length for a reversed list.
type KList[T any] struct {
	gate      *builderGate
	data      []T
	version   uint64
	backing   ListStorage[T]
	arrayList bool
}
type ListStorage[T any] interface {
	Len() int
	Get(int) T
	Set(int, T) T
	Insert(int, T)
	RemoveAt(int) T
	Revision() uint64
}

func (d *Deque[T]) Revision() uint64 {
	if d.view != nil {
		return d.view.Revision()
	}
	return d.version
}
func (l *KList[T]) Revision() uint64 {
	if l.backing != nil {
		return l.backing.Revision()
	}
	return l.version
}
func ListFrom[T any](items []T) *KList[T] {
	if items == nil {
		items = []T{}
	}
	return &KList[T]{data: items}
}
func ListOf[T any](items ...T) *KList[T] { return ListFrom(items) }
func ReferenceList[T any](source any) *KList[T] {
	if source == nil {
		return nil
	}
	switch v := source.(type) {
	case *KList[T]:
		return v
	case []T:
		return ListFrom(v)
	case *[]T:
		if v == nil {
			return nil
		}
		return ListFrom(*v)
	case ListStorage[T]:
		return &KList[T]{backing: v}
	case Collection[T]:
		return ListFrom(v.Values())
	}
	panic(NewClassCastException(Ptr("Expected a list or slice"), nil))
}
func (l *KList[T]) Len() int {
	if l.backing != nil {
		return l.backing.Len()
	}
	return len(l.data)
}
func checkListIndex(index, length int, allowEnd bool) {
	if index < 0 || index > length || !allowEnd && index == length {
		message := "Index " + ToString(index) + " out of bounds for length " + ToString(length)
		if allowEnd {
			message = "Index: " + ToString(index) + ", Size: " + ToString(length)
		}
		panic(NewIndexOutOfBoundsException(&message, nil))
	}
}
func (l *KList[T]) Get(i int) T {
	if l.backing != nil {
		return l.backing.Get(i)
	}
	checkListIndex(i, len(l.data), false)
	return l.data[i]
}
func (l *KList[T]) Set(i int, x T) T {
	l.checkWrite()
	if l.backing != nil {
		return l.backing.Set(i, x)
	}
	checkListIndex(i, len(l.data), false)
	old := l.data[i]
	l.data[i] = x
	return old
}
func (l *KList[T]) Add(x T) bool {
	l.checkWrite()
	if l.backing != nil {
		l.backing.Insert(l.Len(), x)
		return true
	}
	l.data = append(l.data, x)
	l.version++
	return true
}
func (l *KList[T]) Insert(index int, x T) {
	l.checkWrite()
	if l.backing != nil {
		l.backing.Insert(index, x)
		return
	}
	checkListIndex(index, len(l.data), true)
	l.data = slices.Insert(l.data, index, x)
	l.version++
}
func (l *KList[T]) InsertAll(index int, xs []T) bool {
	l.checkWrite()
	checkListIndex(index, l.Len(), true)
	if len(xs) == 0 {
		// java.util.ArrayList registers even an empty insertion as an
		// attempted structural change. ArrayDeque and sublists do not.
		if l.backing == nil && (l.arrayList || l.gate != nil) {
			l.version++
		}
		return false
	}
	if l.backing == nil {
		l.data = slices.Insert(l.data, index, xs...)
		l.version++
		return true
	}
	for i, x := range slices.Clone(xs) {
		l.backing.Insert(index+i, x)
	}
	return true
}
func (l *KList[T]) AddAll(xs []T) bool { return l.InsertAll(l.Len(), xs) }
func (l *KList[T]) RemoveAt(i int) T {
	l.checkWrite()
	if l.backing != nil {
		return l.backing.RemoveAt(i)
	}
	checkListIndex(i, len(l.data), false)
	old := l.data[i]
	l.data = slices.Delete(l.data, i, i+1)
	l.version++
	return old
}
func (l *KList[T]) Remove(x T) bool {
	l.checkWrite()
	if i := l.IndexOf(x); i >= 0 {
		l.RemoveAt(i)
		return true
	}
	return false
}
func (l *KList[T]) Clear() { l.RemoveRange(0, l.Len()) }

func (l *KList[T]) RemoveRange(from, to int) {
	l.checkWrite()
	checkListRange(from, to, l.Len())
	if from == to {
		return
	}
	if l.backing == nil {
		l.data = slices.Delete(l.data, from, to)
		l.version++
	} else if batch, ok := l.backing.(interface{ RemoveRange(int, int) }); ok {
		batch.RemoveRange(from, to)
	} else {
		for i := to - 1; i >= from; i-- {
			l.backing.RemoveAt(i)
		}
	}
}

// A row in [][]T is a Kotlin GoSlice<T>, with structural List equality.
func (l *KList[T]) indexBox() func(T) any {
	switch view := l.backing.(type) {
	case *sliceStorage[T]:
		return view.box
	case *listView[T]:
		return view.source.indexBox()
	}
	return nil
}
func (l *KList[T]) IndexOf(x T) int {
	if box := l.indexBox(); box != nil {
		item := box(x)
		for i := 0; i < l.Len(); i++ {
			if ObjectEquals(box(l.Get(i)), item) {
				return i
			}
		}
		return -1
	}
	for i := 0; i < l.Len(); i++ {
		if ObjectEquals(l.Get(i), x) {
			return i
		}
	}
	return -1
}
func (l *KList[T]) LastIndexOf(x T) int {
	if box := l.indexBox(); box != nil {
		item := box(x)
		for i := l.Len() - 1; i >= 0; i-- {
			if ObjectEquals(box(l.Get(i)), item) {
				return i
			}
		}
		return -1
	}
	for i := l.Len() - 1; i >= 0; i-- {
		if ObjectEquals(l.Get(i), x) {
			return i
		}
	}
	return -1
}
func (l *KList[T]) Contains(x T) bool {
	if methods := methodsOf[T](l, false); methods != nil && methods.Contains != nil {
		return methods.Contains(x)
	}
	return l.IndexOf(x) >= 0
}
func (l *KList[T]) Values() []T {
	if l == nil {
		return nil
	}
	if l.backing == nil {
		return l.data
	}
	result := make([]T, l.Len())
	for i := range result {
		result[i] = l.Get(i)
	}
	return result
}

// Indexed traverses live list storage with the same structural checks
// as iterator(). The compiler retains the cursor directly across suspends.
func (l *KList[T]) Indexed() iter.Seq2[int, T] {
	return func(yield func(int, T) bool) {
		cursor := l.collectionCursor(0)
		for index := 0; cursor.HasNext(); index++ {
			if !yield(index, cursor.Next()) {
				return
			}
		}
	}
}
func (l *KList[T]) All() iter.Seq[T] {
	return func(yield func(T) bool) {
		for i := 0; i < l.Len(); i++ {
			if !yield(l.Get(i)) {
				return
			}
		}
	}
}
func (l *KList[T]) Iterator() Iterator[T] { return l.collectionCursor(0) }
func (l *KList[T]) collectionCursor(index int) *Cursor[T] {
	checkListIndex(index, l.Len(), true)
	if l.backing != nil && readOnlyList(l) {
		return &Cursor[T]{cursorPosition: &cursorPosition{readOnly: true, index: index, last: -1, expected: l.Revision()},
			version: l.Revision, size: l.Len, read: l.Get}
	}
	return &Cursor[T]{cursorPosition: &cursorPosition{index: index, last: -1, expected: l.Revision()}, version: l.Revision, size: l.Len, read: l.Get,
		remove: func(i int) { l.RemoveAt(i) }, insert: l.Insert, replace: func(i int, v T) { l.Set(i, v) }}
}
func (l *KList[T]) Grow(n int) {
	l.checkWrite()
	if n < 0 {
		panic(NewIllegalArgumentException(Ptr("Illegal capacity"), nil))
	}
	if l.backing == nil {
		l.data = slices.Grow(l.data, n)
	}
}
func (l *KList[T]) Trim() {
	l.checkWrite()
	if l.backing == nil {
		l.data = slices.Clip(slices.Clone(l.data))
		l.version++
	}
}
func (l *KList[T]) WriteValues(values []T) {
	l.checkWrite()
	if len(values) != l.Len() {
		panic(NewIllegalArgumentException(nil, nil))
	}
	if l.backing == nil {
		copy(l.data, values)
		return
	}
	for i, v := range values {
		l.Set(i, v)
	}
}
func (l *KList[T]) SortBy(cmp func(T, T) int) {
	l.checkWrite()
	items := l.Values()
	slices.SortStableFunc(items, cmp)
	if l.backing != nil {
		l.WriteValues(items)
	}
}
func (l *KList[T]) Sort() { l.SortBy(Compare[T]) }
func (l *KList[T]) Shuffle(random RandomSource) {
	l.checkWrite()
	xs := l.Values()
	Shuffle(xs, random)
	if l.backing != nil {
		l.WriteValues(xs)
	}
}

func (l *KList[T]) String() string {
	if l == nil {
		return "null"
	}
	if values, ok := l.logicalArrayElements(); ok {
		return listText(l, values)
	}
	return listText(l, l.Values())
}
func (l *KList[T]) HashCode() int {
	if values, ok := l.logicalArrayElements(); ok {
		return ArrayShallowHash(values)
	}
	return ArrayShallowHash(l.Values())
}
func (l *KList[T]) Equals(x any) bool {
	if other, ok := x.(*KList[T]); ok && l == other {
		return true
	}
	return listValuesEqual(l.listElements(), x)
}
func (l *KList[T]) listElements() any {
	if values, ok := l.logicalArrayElements(); ok {
		return values
	}
	return l.Values()
}

type nullSlots interface{ nullSlot(int) bool }

func (l *KList[T]) nullSlot(i int) bool {
	slots, ok := l.backing.(nullSlots)
	return ok && slots.nullSlot(i)
}

// Array-backed views can contain a foreign null in a slot that would
// otherwise be materialized as the zero value of a non-null Go scalar.
func (l *KList[T]) logicalArrayElements() ([]any, bool) {
	if l == nil {
		return nil, false
	}
	if storage, ok := l.backing.(*sliceStorage[T]); ok && storage.box != nil {
		result := make([]any, l.Len())
		for i := range result {
			result[i] = storage.readAny(i)
		}
		return result, true
	}
	slots, ok := l.backing.(nullSlots)
	if !ok {
		return nil, false
	}
	result := make([]any, l.Len())
	for i := range result {
		if !slots.nullSlot(i) {
			result[i] = l.readAny(i)
		}
	}
	return result, true
}
func (v *listView[T]) readAny(i int) any         { return v.source.readAny(v.index(i, false)) }
func (v *widenedList[S, T]) readAny(i int) any   { return v.src.readAny(i) }
func (v *listView[T]) nullSlot(i int) bool       { return v.source.nullSlot(v.index(i, false)) }
func (v *widenedList[S, T]) nullSlot(i int) bool { return v.src.nullSlot(i) }
func (d *Deque[T]) listElements() any            { return d.Values() }

type listView[T any] struct {
	source    *KList[T]
	reverse   bool
	offset, n int
	revision  uint64
}

func checkListRange(from, to, size int) {
	if from < 0 || to > size {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	if from > to {
		panic(NewIllegalArgumentException(nil, nil))
	}
}
func (l *KList[T]) SubList(from, to int) *KList[T] {
	checkListRange(from, to, l.Len())
	return &KList[T]{gate: l.gate, backing: &listView[T]{source: l, offset: from, n: to - from, revision: l.Revision()}}
}
func (l *KList[T]) AsReversed() *KList[T] {
	return &KList[T]{gate: l.gate, backing: &listView[T]{source: l, reverse: true}}
}
func (v *listView[T]) Revision() uint64 { return v.source.Revision() }
func (v *listView[T]) Len() int {
	if v.reverse {
		return v.source.Len()
	}
	if v.revision != v.source.Revision() {
		panic(NewConcurrentModificationException(nil, nil))
	}
	return v.n
}
func (v *listView[T]) index(i int, insert bool) int {
	n := v.Len()
	if v.reverse && (i < 0 || i > n || !insert && i == n) {
		kind, limit := "Element", n-1
		if insert {
			kind, limit = "Position", n
		}
		message := kind + " index " + ToString(i) + " must be in range [0.." + ToString(limit) + "]."
		panic(NewIndexOutOfBoundsException(&message, nil))
	}
	checkListIndex(i, n, insert)
	if v.reverse {
		if insert {
			return n - i
		}
		return n - 1 - i
	}
	return i + v.offset
}
func (v *listView[T]) Get(i int) T      { return v.source.Get(v.index(i, false)) }
func (v *listView[T]) Set(i int, x T) T { return v.source.Set(v.index(i, false), x) }
func (v *listView[T]) Insert(i int, x T) {
	v.source.Insert(v.index(i, true), x)
	v.revision = v.source.Revision()
	v.n++
}
func (v *listView[T]) RemoveRange(from, to int) {
	size := v.Len()
	checkListRange(from, to, size)
	if v.reverse {
		v.source.RemoveRange(size-to, size-from)
	} else {
		v.source.RemoveRange(v.offset+from, v.offset+to)
		v.n -= to - from
	}
	v.revision = v.source.Revision()
}
func (v *listView[T]) RemoveAt(i int) T {
	x := v.source.RemoveAt(v.index(i, false))
	v.revision = v.source.Revision()
	v.n--
	return x
}

// ProjectedArrayList distinguishes a live asList view from a toList snapshot.
// Go infers the physical slice element type after Kotlin use-site projection.
func ProjectedArrayList[S, T any](values []T, copyItems bool) *KList[S] {
	if same, ok := any(values).([]S); ok {
		if copyItems {
			same = slices.Clone(same)
		}
		return ListFrom(same)
	}
	if copyItems {
		return ListFrom(WidenList[S](values))
	}
	return WidenKList[S](ListFrom(values))
}

// A widened read-only list keeps observing mutations to its source.
type widenedList[S, T any] struct {
	src     *KList[T]
	convert func(T) S
}

func WidenKList[S, T any](src *KList[T]) *KList[S] {
	return WidenKListBy(src, func(value T) S { return Widen[S](value) })
}
func WidenKListBy[S, T any](src *KList[T], convert func(T) S) *KList[S] {
	if src == nil {
		return nil
	}
	return &KList[S]{backing: &widenedList[S, T]{src, convert}}
}
func (v *widenedList[S, T]) Len() int         { return v.src.Len() }
func (v *widenedList[S, T]) Revision() uint64 { return v.src.Revision() }
func (v *widenedList[S, T]) Get(i int) S {
	if v.src.nullSlot(i) {
		var zero S
		return zero
	}
	return v.convert(v.src.Get(i))
}
func (v *widenedList[S, T]) Set(i int, x S) S  { panic(NewUnsupportedOperationException(nil, nil)) }
func (v *widenedList[S, T]) Insert(i int, x S) { panic(NewUnsupportedOperationException(nil, nil)) }
func (v *widenedList[S, T]) RemoveAt(i int) S  { panic(NewUnsupportedOperationException(nil, nil)) }

// ElementAddress exposes an address only for actual contiguous storage.
// A later structural mutation can invalidate it, as for a Go slice element.
func (l *KList[T]) ElementAddress(index int) *T {
	if v, ok := l.backing.(*listView[T]); ok {
		return v.source.ElementAddress(v.index(index, false))
	}
	if l.backing != nil {
		panic(NewUnsupportedOperationException(Ptr("No contiguous storage for this list element"), nil))
	}
	checkListIndex(index, len(l.data), false)
	return &l.data[index]
}

// Widening adapts Go's generic representation, but does not create a
// different Kotlin object. A real subList or reversed view keeps its own identity.
func (v *widenedList[S, T]) originalList() any { return v.src }
func (l *KList[T]) identitySource() any {
	if l != nil && l.gate == &sealedEmpty {
		return &emptyListIdentity
	}
	if l == nil {
		return nil
	}
	if provider, ok := l.backing.(interface{ originalList() any }); ok {
		return provider.originalList()
	}
	if _, ok := l.backing.(*Deque[T]); ok {
		return l.backing
	}
	return l
}
