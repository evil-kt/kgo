package rt

import "iter"

// Erase only at a projection boundary. Actual key lookup, iteration order
// and mutation stay with the source collection, including Go-backed maps.
type mapAccess interface {
	changeNumber() uint64
	Len() int
	Clear()
	lookupAny(any) (any, bool)
	putAny(any, any)
	removeAnyKey(any) bool
	entriesAny(func(any, any) bool)
	defaultAny(any) (any, bool)
}

func (m *HashMap[K, V]) changeNumber() uint64 {
	base := m.backing()
	if p, ok := base.native.(*mapProjection[K, V]); ok {
		return p.src.changeNumber()
	}
	return base.version
}

func (m *HashMap[K, V]) lookupAny(raw any) (any, bool) {
	if p, projected := m.backing().native.(*mapProjection[K, V]); projected {
		return p.src.lookupAny(raw)
	}
	key, ok := projectedKey[K](raw)
	if !ok {
		return nil, false
	}
	value, ok := m.Get(key)
	if !ok {
		return nil, false
	}
	return Erase(value), true
}
func (m *HashMap[K, V]) putAny(rawKey, rawValue any) {
	base := m.backing()
	base.checkWrite()
	if p, projected := base.native.(*mapProjection[K, V]); projected {
		p.src.putAny(rawKey, rawValue)
		return
	}
	key, ok := projectedKey[K](rawKey)
	value, valid := projectedKey[V](rawValue)
	if !ok || !valid {
		if !base.arrayIdentity || base.native != nil {
			panic(NewClassCastException(Ptr("Incompatible map entry"), nil))
		}
		// An unchecked Kotlin cast can widen the write domain (for
		// example from Int to Int?). Change representation only on the
		// first otherwise-unrepresentable write. Every existing view
		// still references this same backing table.
		wide := KotlinMapOf[any, any]()
		base.entriesAny(func(k, v any) bool { wide.Put(k, v); return true })
		wide.gate = base.gate
		wide.version = base.version
		base.native = &mapProjection[K, V]{src: wide}
		base.entries = nil
		base.buckets = nil
		base.n = 0
		wide.putAny(rawKey, rawValue)
		return
	}
	m.Put(key, value)
}
func (m *HashMap[K, V]) removeAnyKey(raw any) bool {
	if p, projected := m.backing().native.(*mapProjection[K, V]); projected {
		return p.src.removeAnyKey(raw)
	}
	key, ok := projectedKey[K](raw)
	return ok && m.Remove(key)
}
func (m *HashMap[K, V]) entriesAny(yield func(any, any) bool) {
	if p, projected := m.backing().native.(*mapProjection[K, V]); projected {
		p.src.entriesAny(yield)
		return
	}
	for key, value := range m.All() {
		if !yield(Erase(key), Erase(value)) {
			return
		}
	}
}
func (m *HashMap[K, V]) defaultAny(raw any) (any, bool) {
	if m.defaultValue == nil {
		return nil, false
	}
	key, ok := projectedKey[K](raw)
	if !ok {
		return nil, false
	}
	return Erase(m.defaultValue(key)), true
}
func (m *HashMap[K, V]) projectedSource() any {
	if m != nil {
		if p, ok := m.native.(*mapProjection[K, V]); ok {
			return unprojected(p.src)
		}
	}
	return nil
}

type mapProjection[K, V any] struct{ src mapAccess }

func (p *mapProjection[K, V]) ownOrder() {}
func (p *mapProjection[K, V]) size() int { return p.src.Len() }
func (p *mapProjection[K, V]) clear()    { p.src.Clear() }
func (p *mapProjection[K, V]) get(key K) (V, bool) {
	value, ok := p.src.lookupAny(key)
	if !ok {
		var zero V
		return zero, false
	}
	return Widen[V](value), true
}
func (p *mapProjection[K, V]) put(key K, value V) { p.src.putAny(key, value) }
func (p *mapProjection[K, V]) remove(key K) bool  { return p.src.removeAnyKey(key) }
func (p *mapProjection[K, V]) visit() iter.Seq2[K, V] {
	return func(yield func(K, V) bool) {
		p.src.entriesAny(func(key, value any) bool { return yield(Widen[K](key), Widen[V](value)) })
	}
}

func ProjectMap[K, V any](source any, nullable, safe bool) *HashMap[K, V] {
	if isNilValue(source) {
		if safe || nullable {
			return nil
		}
		panic(NewNullPointerException(nil, nil))
	}
	if typed, ok := source.(*HashMap[K, V]); ok {
		return typed
	}
	base := unprojected(source)
	if typed, ok := base.(*HashMap[K, V]); ok {
		return typed
	}
	src, ok := base.(mapAccess)
	if !ok {
		if safe {
			return nil
		}
		castFail(source, "kotlin.collections.Map")
	}
	return &HashMap[K, V]{arrayIdentity: true, native: &mapProjection[K, V]{src}}
}

type setAccess interface {
	changeNumber() uint64
	Len() int
	Clear()
	hasAny(any) bool
	addAny(any) bool
	removeAny(any) bool
	itemsAny(func(any) bool)
}

func (s *HashSet[E]) hasAny(raw any) bool {
	item, ok := projectedKey[E](raw)
	if ok && !isNilValue(item) {
		return s.Has(item)
	}
	if isNilValue(raw) || isEntryValue(raw) {
		for value := range s.All() {
			if ObjectEquals(value, raw) {
				return true
			}
		}
	}
	return false
}
func isEntryValue(raw any) bool { _, ok := raw.(entryParts); return ok }
func (s *HashSet[E]) addAny(raw any) bool {
	item, ok := projectedKey[E](raw)
	if !ok {
		panic(NewClassCastException(Ptr("Incompatible set element"), nil))
	}
	return s.Add(item)
}
func (s *HashSet[E]) removeAny(raw any) bool { return ProjectedRemoveElement[E](s, raw) }
func (s *HashSet[E]) itemsAny(yield func(any) bool) {
	for e := range s.All() {
		if !yield(Erase(e)) {
			return
		}
	}
}
func (s *HashSet[E]) projectedSource() any {
	if s != nil && s.view != nil {
		return s.view.original
	}
	return nil
}

func ProjectSet[E any](source any, nullable, safe bool) *HashSet[E] {
	return projectSetBy(source, nullable, safe, Widen[E])
}
func projectSetBy[E any](source any, nullable, safe bool, read func(any) E) *HashSet[E] {
	if isNilValue(source) {
		if safe || nullable {
			return nil
		}
		panic(NewNullPointerException(nil, nil))
	}
	if typed, ok := source.(*HashSet[E]); ok {
		return typed
	}
	base := unprojected(source)
	if typed, ok := base.(*HashSet[E]); ok {
		return typed
	}
	src, ok := base.(setAccess)
	if !ok {
		if safe {
			return nil
		}
		castFail(source, "kotlin.collections.Set")
	}
	return &HashSet[E]{m: HashMap[E, struct{}]{arrayIdentity: true}, view: &setView[E]{
		original: src, revision: src.changeNumber, size: src.Len, clear: src.Clear,
		contains: func(x E) bool { return src.hasAny(x) },
		add:      func(x E) bool { return src.addAny(x) },
		remove:   func(x E) bool { return src.removeAny(x) },
		all:      func(yield func(E) bool) { src.itemsAny(func(x any) bool { return yield(read(x)) }) },
	}}
}
