package rt

// Non-generic markers implement erased Kotlin type tests without conflating
// the storage of a Kotlin array with a GoSlice or an ordinary List.
type collectionType interface{ collectionKind() string }
type iterableView interface{ erasedIterator() Iterator[any] }

func (l *KList[T]) collectionKind() string {
	if _, fixed := l.backing.(enumStorage[T]); fixed {
		return "EnumEntries"
	}
	return "List"
}
func (*Deque[T]) collectionKind() string              { return "ArrayDeque" }
func (*HashSet[T]) collectionKind() string            { return "Set" }
func (*HashMap[K, V]) collectionKind() string         { return "Map" }
func (*AbstractCollection[T]) collectionKind() string { return "Collection" }
func (*valueView[K, V]) collectionKind() string       { return "Collection" }
func (l *KList[T]) erasedIterator() Iterator[any]     { return WidenIterator[any](l.Iterator()) }
func (s *HashSet[T]) erasedIterator() Iterator[any]   { return WidenIterator[any](s.Iterator()) }
func (d *Deque[T]) erasedIterator() Iterator[any]     { return WidenIterator[any](d.Iterator()) }
func (a *AbstractCollection[T]) erasedIterator() Iterator[any] {
	return WidenIterator[any](a.Iterator())
}
func (v *valueView[K, V]) erasedIterator() Iterator[any] { return WidenIterator[any](v.Iterator()) }

func (*Deque[T]) abstractListClass() string { return "AbstractMutableList" }
func (l *KList[T]) abstractListClass() string {
	if methods, ok := l.backing.(*listCallbacks[T]); ok {
		if methods.set != nil {
			return "AbstractMutableList"
		}
		return "AbstractList"
	}
	return ""
}

func (l *KList[T]) readOnlyList() bool {
	switch v := l.backing.(type) {
	case *sliceStorage[T], enumStorage[T]:
		return true
	case *listCallbacks[T]:
		return v.set == nil
	case *listView[T]:
		return readOnlyList(v.source)
	}
	return l.gate == &sealedEmpty
}
func readOnlyList(value any) bool {
	l, ok := originalIdentity(value).(interface{ readOnlyList() bool })
	return ok && l.readOnlyList()
}

func IsCollectionType(value any, target string, nullable bool) bool {
	value = originalIdentity(value)
	if isNullCollection(value) {
		return nullable
	}
	switch target {
	case "GoSlice":
		return headerOf(value) != nil
	case "MutableList", "MutableCollection", "MutableIterable":
		if readOnlyList(value) {
			return false
		}
	}
	if _, empty := value.(*emptyIdentity); empty {
		switch target {
		case "MutableList", "MutableSet", "MutableMap", "MutableCollection", "MutableIterable":
			return false
		}
	}
	if target == "RandomAccess" || target == "ArrayList" {
		kind, ok := value.(interface{ listTraits() (bool, bool) })
		if !ok {
			return false
		}
		array, random := kind.listTraits()
		if target == "RandomAccess" {
			return random
		}
		return array
	}
	// Unsigned arrays implement read-only Collection. A signed byte
	// array has the same byte storage in Go but is never boxedUBytes.
	switch value.(type) {
	case boxedUBytes, []uint, []uint16, []uint64:
		return target == "Iterable" || target == "Collection"
	}
	if target == "AbstractMutableList" || target == "AbstractList" {
		impl, ok := value.(interface{ abstractListClass() string })
		return ok && impl.abstractListClass() == target
	}
	typed, ok := value.(collectionType)
	if !ok {
		return false
	}
	kind := typed.collectionKind()
	switch target {
	case "HashMap", "LinkedHashMap", "HashSet", "LinkedHashSet":
		impl, ok := value.(interface{ hashImplementation() hashImplementation })
		if !ok || impl.hashImplementation() == abstractHash {
			return false
		}
		if (target == "LinkedHashMap" || target == "LinkedHashSet") && impl.hashImplementation() != linkedHash {
			return false
		}
		if kind == "Map" {
			return target == "HashMap" || target == "LinkedHashMap"
		}
		return kind == "Set" && (target == "HashSet" || target == "LinkedHashSet")
	case "List":
		return kind == "List" || kind == "ArrayDeque" || kind == "EnumEntries"
	case "MutableList":
		return kind == "List" || kind == "ArrayDeque"
	case "Collection", "Iterable":
		return kind != "Map"
	case "MutableCollection", "MutableIterable":
		return kind != "Map" && kind != "EnumEntries"
	case "MutableSet":
		return kind == "Set"
	case "MutableMap":
		return kind == "Map"
	}
	return kind == target
}
