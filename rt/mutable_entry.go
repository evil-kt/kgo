package rt

import "iter"

// MutableEntry retains its owner so setValue also changes later map lookups.
// The last observed value remains available if the caller removes the entry.
type MutableEntry[K, V any] struct {
	Entry[K, V]
	owner    *HashMap[K, V]
	revision uint64
	custom   *entryMethods[K, V]
}

type entryMethods[K, V any] struct {
	key      func() K
	value    func() V
	setValue func(V) V
}

func NewMutableEntry[K, V any](key func() K, value func() V, setValue func(V) V) *MutableEntry[K, V] {
	return &MutableEntry[K, V]{custom: &entryMethods[K, V]{key, value, setValue}}
}
func (e *MutableEntry[K, V]) verify() {
	if e.owner != nil {
		if gate := e.owner.builder(); gate != nil && e.revision != e.owner.changeNumber() {
			panic(NewConcurrentModificationException(nil, nil))
		}
	}
}
func (e *MutableEntry[K, V]) CurrentKey() K {
	e.verify()
	if e.custom != nil {
		return e.custom.key()
	}
	return e.Key
}

func (e *MutableEntry[K, V]) Current() V {
	e.verify()
	if e.custom != nil {
		return e.custom.value()
	}
	if e.owner == nil {
		return e.Value
	}
	if v, ok := e.owner.Get(e.Key); ok {
		return v
	}
	return e.Value
}
func (e *MutableEntry[K, V]) SetValue(v V) V {
	if e.custom != nil {
		return e.custom.setValue(v)
	}
	old := e.Current()
	e.owner.Put(e.Key, v)
	e.Value = v
	return old
}
func (e *MutableEntry[K, V]) Snapshot() Entry[K, V] {
	return Entry[K, V]{Key: e.CurrentKey(), Value: e.Current()}
}
func (e *MutableEntry[K, V]) String() string        { return e.Snapshot().String() }
func (e *MutableEntry[K, V]) HashCode() int         { return e.Snapshot().HashCode() }
func (e *MutableEntry[K, V]) Equals(other any) bool { return e.Snapshot().Equals(other) }

func MutableEntries[K, V any](m *HashMap[K, V]) *HashSet[*MutableEntry[K, V]] {
	contains := func(e *MutableEntry[K, V]) bool {
		if e == nil {
			return false
		}
		v, ok := m.Get(e.CurrentKey())
		return ok && m.backing().objectEqual(v, e.Current())
	}
	var all iter.Seq[*MutableEntry[K, V]] = func(yield func(*MutableEntry[K, V]) bool) {
		for k, v := range m.All() {
			entry := &MutableEntry[K, V]{Entry: Entry[K, V]{Key: k, Value: v}, owner: m}
			if g := m.builder(); g != nil {
				entry.revision = m.changeNumber()
			}
			if !yield(entry) {
				return
			}
		}
	}
	cursor := func(index int) *Cursor[*MutableEntry[K, V]] {
		// Hold keys, not entry objects. Iterator.remove advances the
		// iterator's version; the next entry is created at that version.
		keys := m.Keys().Values()
		return mapCursor(m, keys, index, func(k K) *MutableEntry[K, V] {
			return &MutableEntry[K, V]{Entry: Entry[K, V]{Key: k, Value: m.GetValue(k)}, owner: m, revision: m.changeNumber()}
		})
	}
	return &HashSet[*MutableEntry[K, V]]{view: &setView[*MutableEntry[K, V]]{
		cursor: cursor, revision: m.changeNumber, checkWrite: m.checkWrite, size: m.Len, contains: contains, clear: m.Clear, all: all,
		remove: func(e *MutableEntry[K, V]) bool { return contains(e) && m.Remove(e.CurrentKey()) },
	}}
}

func MutableMapIterator[K, V any](m *HashMap[K, V]) *Cursor[*MutableEntry[K, V]] {
	return ListCursor[*MutableEntry[K, V]](MutableEntries(m), 0)
}
