package rt

import "iter"

// A default belongs to a wrapper, never to the underlying map. In particular,
// m[key], m.getOrElse and m.getValue disagree on the missing-key case.
func (m *HashMap[K, V]) backing() *HashMap[K, V] {
	if m.delegate != nil {
		return m.delegate
	}
	return m
}

func (m *HashMap[K, V]) WithDefault(f func(K) V) *HashMap[K, V] {
	return &HashMap[K, V]{delegate: m.backing(), defaultValue: f}
}

// Key and entry views have no independent storage. A view can remove and
// clear, but adding a new key is not meaningful without a map value.
type setView[E any] struct {
	revision   func() uint64
	cursor     func(int) *Cursor[E]
	checkWrite func()
	original   any
	methods    *CollectionMethods[E]
	add        func(E) bool
	size       func() int
	contains   func(E) bool
	remove     func(E) bool
	clear      func()
	all        iter.Seq[E]
}

func MapKeysView[K, V any](m *HashMap[K, V]) *HashSet[K] {
	return &HashSet[K]{m: HashMap[K, struct{}]{arrayIdentity: m.backing().arrayIdentity}, view: &setView[K]{
		revision: m.changeNumber, checkWrite: m.checkWrite, size: m.Len, contains: m.Has, remove: m.Remove, clear: m.Clear,
		all: func(yield func(K) bool) {
			for k := range m.All() {
				if !yield(k) {
					return
				}
			}
		},
	}}
}
func MapEntriesView[K, V any](m *HashMap[K, V]) *HashSet[Entry[K, V]] {
	contains := func(e Entry[K, V]) bool { v, ok := m.Get(e.Key); return ok && m.backing().objectEqual(v, e.Value) }
	return &HashSet[Entry[K, V]]{view: &setView[Entry[K, V]]{
		revision: m.changeNumber, checkWrite: m.checkWrite, size: m.Len, contains: contains, clear: m.Clear, all: m.Sequence(),
		remove: func(e Entry[K, V]) bool { return contains(e) && m.Remove(e.Key) },
	}}
}

func PairEntry[K, V any](p *Pair[K, V]) Entry[K, V] {
	return Entry[K, V]{Key: p.First, Value: p.Second}
}
func (e Entry[K, V]) String() string { return ToString(e.Key) + "=" + ToString(e.Value) }
func (e Entry[K, V]) HashCode() int  { return ObjectHash(e.Key) ^ ObjectHash(e.Value) }

// Map.Entry equality is independent of the static key/value types.
type entryParts interface{ entryParts() (any, any) }

func (e Entry[K, V]) entryParts() (any, any)         { return e.Key, e.Value }
func (e *MutableEntry[K, V]) entryParts() (any, any) { return e.CurrentKey(), e.Current() }
func (e Entry[K, V]) Equals(other any) bool {
	view, ok := other.(entryParts)
	if !ok || isNilValue(view) {
		return false
	}
	k, v := view.entryParts()
	return ObjectEquals(e.Key, k) && ObjectEquals(e.Value, v)
}

func ProjectEntry[K, V any](view entryParts) Entry[K, V] {
	key, value := view.entryParts()
	return Entry[K, V]{Key: Widen[K](key), Value: Widen[V](value)}
}
