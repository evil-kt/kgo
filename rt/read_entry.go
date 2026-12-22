package rt

import "iter"

// ReadEntry is the read-only Kotlin view of a map entry. A Kotlin object,
// a mutable entry and a projected entry can all be observed through it.
// Entry remains the lightweight key/value value used to build native maps.
type ReadEntry[K, V any] interface {
	entryParts
	CurrentKey() K
	Current() V
}

func (e Entry[K, V]) CurrentKey() K { return e.Key }
func (e Entry[K, V]) Current() V    { return e.Value }

// EntryAccess is embedded by a Kotlin class implementing Map.Entry. Bind
// its properties to method values. A getter can be computed or have effects,
// so reading a key must not eagerly evaluate the value.
type EntryAccess[K, V any] struct {
	key   func() K
	value func() V
}

func NewEntryAccess[K, V any](key func() K, value func() V) *EntryAccess[K, V] {
	return &EntryAccess[K, V]{key: key, value: value}
}
func (e *EntryAccess[K, V]) CurrentKey() K          { return e.key() }
func (e *EntryAccess[K, V]) Current() V             { return e.value() }
func (e *EntryAccess[K, V]) entryParts() (any, any) { return e.key(), e.value() }

type erasedEntry interface {
	entryParts
	entryKey() any
	entryValue() any
}

func (e *EntryAccess[K, V]) entryKey() any    { return Erase(e.key()) }
func (e *EntryAccess[K, V]) entryValue() any  { return Erase(e.value()) }
func (e Entry[K, V]) entryKey() any           { return Erase(e.Key) }
func (e Entry[K, V]) entryValue() any         { return Erase(e.Value) }
func (e *MutableEntry[K, V]) entryKey() any   { return Erase(e.CurrentKey()) }
func (e *MutableEntry[K, V]) entryValue() any { return Erase(e.Current()) }

type projectedEntry[K, V any] struct{ erasedEntry }

func (e *projectedEntry[K, V]) identitySource() any { return e.erasedEntry }
func (e *projectedEntry[K, V]) CurrentKey() K       { return Widen[K](e.entryKey()) }
func (e *projectedEntry[K, V]) Current() V          { return Widen[V](e.entryValue()) }
func (e *projectedEntry[K, V]) Equals(other any) bool {
	return ObjectEquals(e.erasedEntry, originalIdentity(other))
}
func (e *projectedEntry[K, V]) HashCode() int  { return ObjectHash(e.erasedEntry) }
func (e *projectedEntry[K, V]) String() string { return ToString(e.erasedEntry) }

func IsReadEntry(x any, nullable bool) bool {
	if isNilValue(x) {
		return nullable
	}
	_, ok := x.(erasedEntry)
	return ok
}
func CastReadEntry[K, V any](x any, nullable, safe bool) ReadEntry[K, V] {
	if isNilValue(x) {
		if safe || nullable {
			return nil
		}
		castFail(nil, "kotlin.collections.Map.Entry")
	}
	if match, ok := x.(ReadEntry[K, V]); ok {
		return match
	}
	if entry, ok := originalIdentity(x).(erasedEntry); ok {
		if match, ok := entry.(ReadEntry[K, V]); ok {
			return match
		}
		return &projectedEntry[K, V]{entry}
	}
	if safe {
		return nil
	}
	castFail(x, "kotlin.collections.Map.Entry")
	return nil
}

// Entries explicitly copied out of a map are immutable. Repeated copy()
// of the same detached entry keeps its Kotlin object identity. A live map
// view or a user implementation must first snapshot both properties.
func (Entry[K, V]) detachedEntry() bool         { return true }
func (*MutableEntry[K, V]) detachedEntry() bool { return false }
func IsDetachedEntry(value any) bool {
	detached, ok := originalIdentity(value).(interface{ detachedEntry() bool })
	return ok && detached.detachedEntry()
}

func ReadEntryOf[K, V any](key K, value V) ReadEntry[K, V] {
	return &Entry[K, V]{Key: key, Value: value}
}

// Kotlin map reads keep their owner and observe replacements of a mapped
// value. The public read-only type exposes no mutator.
func ReadSequence[K, V any](m *HashMap[K, V]) iter.Seq[ReadEntry[K, V]] {
	return func(yield func(ReadEntry[K, V]) bool) {
		for entry := range MutableEntries(m).All() {
			if !yield(entry) {
				return
			}
		}
	}
}
func ReadMapEntries[K, V any](m *HashMap[K, V]) *HashSet[ReadEntry[K, V]] {
	if adapter, ok := m.backing().native.(*abstractEntries[K, V]); ok && adapter.read != nil {
		return adapter.read()
	}
	contains := func(entry ReadEntry[K, V]) bool {
		if isNilValue(entry) {
			return false
		}
		v, ok := m.Get(entry.CurrentKey())
		return ok && m.backing().objectEqual(v, entry.Current())
	}
	return &HashSet[ReadEntry[K, V]]{view: &setView[ReadEntry[K, V]]{
		revision: m.changeNumber, checkWrite: m.checkWrite, size: m.Len, contains: contains,
		clear: m.Clear, all: ReadSequence(m),
		remove: func(entry ReadEntry[K, V]) bool { return contains(entry) && m.Remove(entry.CurrentKey()) },
	}}
}
func ReadMapIterator[K, V any](m *HashMap[K, V]) Iterator[ReadEntry[K, V]] {
	return ReadMapEntries(m).Iterator()
}
func NewReadMapBase[K, V any](entries func() *HashSet[ReadEntry[K, V]], methods ...MapMethods[K, V]) *HashMap[K, V] {
	return &HashMap[K, V]{native: &abstractEntries[K, V]{methods: optionalMethods(methods), read: entries}}
}

// Kotlin collection types are covariant. A mutable entry with one pair
// of type arguments does not implement the Go interface of another pair.
// Keep the underlying iterator and project each entry only when read.
type readEntryIterator[K, V any] struct{ source Iterator[any] }

func (it *readEntryIterator[K, V]) HasNext() bool { return it.source.HasNext() }
func (it *readEntryIterator[K, V]) Next() ReadEntry[K, V] {
	return CastReadEntry[K, V](it.source.Next(), true, false)
}
func ReadEntryIterator[K, V any](source any) Iterator[ReadEntry[K, V]] {
	if typed, ok := source.(Iterable[ReadEntry[K, V]]); ok {
		return typed.Iterator()
	}
	if typed, ok := source.(Iterator[ReadEntry[K, V]]); ok {
		return typed
	}
	return &readEntryIterator[K, V]{IteratorOf[any](source)}
}
func ReadEntryCollection[K, V any](source any) Collection[ReadEntry[K, V]] {
	if isNilValue(source) {
		return nil
	}
	if typed, ok := source.(Collection[ReadEntry[K, V]]); ok {
		return typed
	}
	return &convertedCollection[ReadEntry[K, V]]{source: source,
		iterator: func() Iterator[ReadEntry[K, V]] { return ReadEntryIterator[K, V](source) }}
}
func ReadEntrySet[K, V any](source any, nullable, safe bool) *HashSet[ReadEntry[K, V]] {
	return projectSetBy(source, nullable, safe, func(value any) ReadEntry[K, V] {
		return CastReadEntry[K, V](value, true, false)
	})
}
