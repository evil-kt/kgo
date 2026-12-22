package rt

import "slices"

// These callbacks exist only for methods explicitly overridden by the user.
// Ordinary collections retain their compact storage. A super call skips the
// outer callback but still uses the virtual primitives (get, put, removeAt).
type CollectionMethods[T any] struct {
	Size        func() int
	Add         func(T) bool
	Remove      func(T) bool
	Clear       func()
	ToArray     func() *KArray[any]
	Contains    func(T) bool
	ContainsAll func(Collection[T]) bool
	AddAll      func(Collection[T]) bool
	InsertAll   func(int, Collection[T]) bool
	RemoveAll   func(Collection[T]) bool
	RetainAll   func(Collection[T]) bool
}
type MapMethods[K, V any] struct {
	Size          func() int
	Get           func(K) any
	Has           func(K) bool
	Put           func(K, V) any
	Remove        func(K) any
	Clear         func()
	ContainsValue func(V) bool
	PutAll        func(*HashMap[K, V])
}

func optionalMethods[M any](methods []M) *M {
	if len(methods) == 0 {
		return nil
	}
	return &methods[0]
}
func methodsOf[T any](dest Collection[T], base bool) *CollectionMethods[T] {
	if base {
		return nil
	}
	switch obj := dest.(type) {
	case *KList[T]:
		if c, ok := obj.backing.(*listCallbacks[T]); ok {
			return c.methods
		}
	case *HashSet[T]:
		if obj.overrides != nil {
			return obj.overrides
		}
		if obj.view != nil {
			return obj.view.methods
		}
	case *AbstractCollection[T]:
		return obj.methods
	}
	return nil
}

func CollectionContainsAll[T, S any](dest Collection[T], elements Collection[S], base bool) bool {
	if m := methodsOf(dest, base); m != nil && m.ContainsAll != nil {
		return m.ContainsAll(CollectionOf[T](elements))
	}
	for it := elements.Iterator(); it.HasNext(); {
		if !dest.Contains(Widen[T](it.Next())) {
			return false
		}
	}
	return true
}

func bulkValues[T, S any](elements Collection[S]) []T {
	source := elements.Values()
	if xs, ok := any(source).([]T); ok {
		return xs
	}
	values := make([]T, len(source))
	for i, x := range source {
		values[i] = Widen[T](x)
	}
	return values
}
func CollectionAddAll[T, S any](dest MutableCollection[T], elements Collection[S], base bool) bool {
	checkCollectionWrite(dest)
	if m := methodsOf[T](dest, base); m != nil && m.AddAll != nil {
		return m.AddAll(CollectionOf[T](elements))
	}
	items := bulkValues[T](elements)
	if list, ok := dest.(interface{ AddAll([]T) bool }); ok {
		return list.AddAll(items)
	}
	changed := false
	for _, x := range items {
		if dest.Add(x) {
			changed = true
		}
	}
	return changed
}
func CollectionInsertAll[T, S any](dest interface {
	MutableCollection[T]
	InsertAll(int, []T) bool
}, index int, elements Collection[S], base bool) bool {
	checkCollectionWrite(dest)
	if m := methodsOf[T](dest, base); m != nil && m.InsertAll != nil {
		return m.InsertAll(index, CollectionOf[T](elements))
	}
	return dest.InsertAll(index, bulkValues[T](elements))
}
func CollectionRemoveAll[T, S any](dest MutableCollection[T], elements Collection[S], base bool) bool {
	checkCollectionWrite(dest)
	if m := methodsOf[T](dest, base); m != nil && m.RemoveAll != nil {
		return m.RemoveAll(CollectionOf[T](elements))
	}
	return collectionFilter(dest, elements, false)
}
func CollectionRetainAll[T, S any](dest MutableCollection[T], elements Collection[S], base bool) bool {
	checkCollectionWrite(dest)
	if m := methodsOf[T](dest, base); m != nil && m.RetainAll != nil {
		return m.RetainAll(CollectionOf[T](elements))
	}
	return collectionFilter(dest, elements, true)
}
func collectionFilter[T, S any](dest MutableCollection[T], elements Collection[S], retain bool) bool {
	// Snapshot membership before mutating the backing collection. The two
	// collections can share the same storage, including through a subList.
	values := slices.Clone(bulkValues[T](elements))
	if d, ok := dest.(*Deque[T]); ok {
		return d.Filter(values, retain)
	}
	matches := func(x T) bool {
		return slices.ContainsFunc(values, func(item T) bool { return ObjectEquals(x, item) })
	}
	if len(values) > 16 {
		set := KotlinSetOf(values...)
		matches = set.Has
	}
	if list, ok := dest.(*KList[T]); ok && list.backing == nil {
		old := len(list.data)
		list.data = slices.DeleteFunc(list.data, func(x T) bool { return matches(x) != retain })
		if len(list.data) == old {
			return false
		}
		list.version++
		return true
	}
	cursor := ListCursor[T](dest, 0)
	changed := false
	for cursor.HasNext() {
		if matches(cursor.Next()) != retain {
			cursor.Remove()
			changed = true
		}
	}
	return changed
}

func mapMethodsOf[K, V any](m *HashMap[K, V], base bool) *MapMethods[K, V] {
	if base {
		return nil
	}
	table := m.backing()
	if table.overrides != nil {
		return table.overrides
	}
	if adapter, ok := table.native.(*abstractEntries[K, V]); ok {
		return adapter.methods
	}
	return nil
}
func MapPutAll[K, V, SK, SV any](dest *HashMap[K, V], source *HashMap[SK, SV], base bool) {
	checkCollectionWrite(dest)
	if methods := mapMethodsOf(dest, base); methods != nil && methods.PutAll != nil {
		if typed, same := any(source).(*HashMap[K, V]); same {
			methods.PutAll(typed)
		} else {
			copy := KotlinMapOf[K, V]()
			MapPutAll(copy, source, true)
			methods.PutAll(copy)
		}
		return
	}
	for k, v := range source.All() {
		dest.Put(Widen[K](k), Widen[V](v))
	}
}
func MapContainsValue[K, V any](m *HashMap[K, V], value any, base bool) bool {
	if methods := mapMethodsOf(m, base); methods != nil && methods.ContainsValue != nil {
		return methods.ContainsValue(Widen[V](value))
	}
	for _, v := range m.All() {
		if ObjectEquals(Widen[any](v), Widen[any](value)) {
			return true
		}
	}
	return false
}
func (d *Deque[T]) SubList(from, to int) *KList[T] {
	return (&KList[T]{backing: d}).SubList(from, to)
}

// The protected collection export hooks share the same logical order
// whether the source is contiguous, a view or a wrapped ring buffer.
// An overridden toArray can have side effects. Use the actual output
// while keeping the target's requested concrete element representation.
func CollectionCopyArray[T, S any](source Collection[S]) []T {
	if methods := methodsOf(source, false); methods != nil && methods.ToArray != nil {
		return OwnedArray(WidenList[T](methods.ToArray().Values()))
	}
	return OwnedArray(WidenList[T](source.Values()))
}

func CollectionArray[T any](source Collection[T]) []any {
	return CollectionArrayInto(source, AllocateArray[[]any](source.Len()))
}
func CollectionArrayInto[T, U any](source Collection[T], destination []U) []U {
	values := source.Values()
	if len(destination) < len(values) {
		destination = AllocateArray[[]U](len(values))
	}
	for i, v := range values {
		destination[i] = Widen[U](v)
	}
	if len(destination) > len(values) {
		var zero U
		destination[len(values)] = zero
	}
	return destination
}

// Set operations preserve custom membership (identity sets, sorted sets)
// and the traversal order of the left operand. A plain iterable is read
// only once, even if it can only be consumed once.
func Membership[T, S any](input Iterable[S]) func(T) bool {
	if collection, ok := input.(Collection[T]); ok {
		return collection.Contains
	}
	keys := KotlinSetOf[T]()
	for it := input.Iterator(); it.HasNext(); {
		keys.Add(Widen[T](it.Next()))
	}
	return keys.Has
}
