package rt

// Optional callbacks belong to the collection object. All aliases obtained
// through Kotlin's mutable interfaces see the same overrides. An explicit
// super call selects the storage methods without disabling other callbacks.
func BindHashMap[K, V any](m *HashMap[K, V], methods MapMethods[K, V]) *HashMap[K, V] {
	m.overrides = &methods
	return m
}
func BindHashSet[E any](s *HashSet[E], methods CollectionMethods[E]) *HashSet[E] {
	s.overrides = &methods
	return s
}
func EraseMapRead[K, R any](fn func(K) R) func(K) any {
	return func(key K) any { return Erase(fn(key)) }
}
func EraseMapWrite[K, V, R any](fn func(K, V) R) func(K, V) any {
	return func(key K, value V) any { return Erase(fn(key, value)) }
}

func (m *HashMap[K, V]) baseRead(key K) any {
	v, ok := m.BaseGet(key)
	if !ok {
		return nil
	}
	return Erase(v)
}
func (m *HashMap[K, V]) replace(key K, value V, base bool) any {
	m.checkWrite()
	m = m.backing()
	if !base && m.overrides != nil && m.overrides.Put != nil {
		return m.overrides.Put(key, value)
	}
	previous := m.baseRead(key)
	m.BasePut(key, value)
	return previous
}
func (m *HashMap[K, V]) deleteKey(key K, base bool) any {
	m.checkWrite()
	m = m.backing()
	if !base && m.overrides != nil && m.overrides.Remove != nil {
		return m.overrides.Remove(key)
	}
	previous := m.baseRead(key)
	m.BaseRemove(key)
	return previous
}

// Only the nullable return slot differs between a generic method and the
// same call with a statically known scalar or a reference type.
func hashOptional[V any](raw any) Opt[V] {
	if isNilValue(raw) {
		return None[V]()
	}
	// A nullable primitive was unboxed at the erased callback boundary.
	// Restore the declared representation before constructing the generic Opt.
	return OptNil(Widen[V](raw))
}
func HashPut[R, K, V any](m *HashMap[K, V], key K, value V, base bool) R {
	return Widen[R](m.replace(key, value, base))
}
func HashPutOpt[K, V any](m *HashMap[K, V], key K, value V, base bool) Opt[V] {
	return hashOptional[V](m.replace(key, value, base))
}
func HashRemove[R, K, V any](m *HashMap[K, V], key K, base bool) R {
	return Widen[R](m.deleteKey(key, base))
}
func HashRemoveOpt[K, V any](m *HashMap[K, V], key K, base bool) Opt[V] {
	return hashOptional[V](m.deleteKey(key, base))
}
func HashBaseGet[R, K, V any](m *HashMap[K, V], key K) R {
	return Widen[R](m.baseRead(key))
}
func HashBaseGetOpt[K, V any](m *HashMap[K, V], key K) Opt[V] {
	return hashOptional[V](m.baseRead(key))
}
