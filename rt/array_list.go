package rt

import (
	"math"
	"slices"
)

// The concrete class and its List / MutableList views use the same storage.
// An upcast never copies or changes the identity of an ArrayList.
func OwnedArrayList[T any](values []T) *KList[T] {
	return &KList[T]{data: values, arrayList: true}
}
func ReferenceArrayList[T any](source any) *KList[T] {
	list := ReferenceList[T](source)
	if list != nil {
		list.arrayList = true
	}
	return list
}
func EmptyArrayList[T any]() *KList[T] { return OwnedArrayList([]T{}) }
func NewArrayList[T any](capacity int) *KList[T] {
	if capacity < 0 {
		panic(NewIllegalArgumentException(Ptr("Illegal Capacity: "+ToString(capacity)), nil))
	}
	return OwnedArrayList(make([]T, 0, capacity))
}
func CopyArrayList[T any](source any) *KList[T] {
	switch values := source.(type) {
	case []T:
		return OwnedArrayList(slices.Clone(values))
	case Collection[T]:
		return OwnedArrayList(slices.Clone(values.Values()))
	}
	list := EmptyArrayList[T]()
	it := IteratorOf[T](source)
	for it.HasNext() {
		list.Add(it.Next())
	}
	return list
}
func NextListCapacity(old, minimum int) int {
	requested := int64(old) + int64(old)/2
	if requested < int64(minimum) {
		requested = int64(minimum)
	}
	const maxBuffer = math.MaxInt32 - 8
	if requested > maxBuffer {
		if minimum > maxBuffer {
			return math.MaxInt32
		}
		return maxBuffer
	}
	return int(requested)
}
func (l *KList[T]) EnsureCapacity(minimum int) {
	l.checkWrite()
	if l.backing != nil || minimum <= cap(l.data) {
		return
	}
	capacity := NextListCapacity(cap(l.data), minimum)
	items := make([]T, len(l.data), capacity)
	copy(items, l.data)
	l.data = items
	l.version++
}
func (l *KList[T]) listTraits() (bool, bool) {
	switch storage := l.backing.(type) {
	case nil, enumStorage[T]:
		return l.arrayList, true
	case *listView[T]:
		_, random := storage.source.listTraits()
		return false, random && !storage.reverse
	case *listCallbacks[T]:
		return false, false
	default:
		return false, true
	}
}
