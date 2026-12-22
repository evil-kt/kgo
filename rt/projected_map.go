package rt

import (
	"reflect"
	"slices"
)

// A lookup through Map<out K,V> may use a key of a different concrete
// type. Incompatible values are misses. Never cast or truncate numbers
// to manufacture a match, and distinguish null from an actual zero key.
func projectedKey[K any](raw any) (K, bool) {
	var zero K
	if isNullCollection(raw) {
		switch reflect.TypeFor[K]().Kind() {
		case reflect.Interface, reflect.Pointer, reflect.Chan, reflect.Func, reflect.Slice, reflect.Map:
			return zero, true
		}
		return zero, false
	}
	raw = unbox(unOpt(raw))
	if key, ok := raw.(K); ok {
		return key, true
	}
	if target := reflect.TypeFor[K](); target.Kind() == reflect.Pointer && target.Elem() == reflect.TypeOf(raw) {
		return Widen[K](raw), true
	}
	return zero, false
}
func ProjectedHas[K, V any](m *HashMap[K, V], raw any) bool {
	key, ok := projectedKey[K](raw)
	return ok && m.Has(key)
}
func projectedValue[K, V any](m *HashMap[K, V], raw any, remove bool) (V, bool) {
	key, ok := projectedKey[K](raw)
	if !ok {
		var zero V
		return zero, false
	}
	value, found := m.Get(key)
	if found && remove {
		m.Remove(key)
	}
	return value, found
}
func ProjectedLookup[R, K, V any](m *HashMap[K, V], raw any, remove bool) R {
	value, found := projectedValue(m, raw, remove)
	if !found {
		var zero R
		return zero
	}
	return Widen[R](value)
}
func ProjectedLookupOpt[K, V any](m *HashMap[K, V], raw any, remove bool) Opt[V] {
	value, found := projectedValue(m, raw, remove)
	if !found {
		return None[V]()
	}
	return OptNil(value)
}

// The covariant containsAll extension can receive Collection<Any?> even
// when the receiver has a much narrower element type.
func ProjectedContainsAll[T, S any](target Collection[T], elements Collection[S]) bool {
	for it := elements.Iterator(); it.HasNext(); {
		candidate, ok := projectedElement(target, it.Next())
		if !ok || !target.Contains(candidate) {
			return false
		}
	}
	return true
}

// A projected collection can be queried with a broader type than it
// stores. Remove the actual element, preserving live map-entry handles.
func projectedElement[T any](target Collection[T], raw any) (T, bool) {
	if !isNilValue(raw) {
		if value, ok := projectedKey[T](raw); ok {
			return value, true
		}
	}
	for it := target.Iterator(); it.HasNext(); {
		v := it.Next()
		if ObjectEquals(v, raw) {
			return v, true
		}
	}
	var zero T
	return zero, false
}

func ProjectedRemoveElement[T any](target MutableCollection[T], raw any) bool {
	checkCollectionWrite(target)
	item, ok := projectedElement[T](target, raw)
	return ok && target.Remove(item)
}
func ProjectedRemoveAll[T, S any](target MutableCollection[T], elements Collection[S]) bool {
	checkCollectionWrite(target)
	if same, ok := any(elements).(Collection[T]); ok {
		return CollectionRemoveAll(target, same, false)
	}
	return filterProjection(target, elements, false)
}
func ProjectedRetainAll[T, S any](target MutableCollection[T], elements Collection[S]) bool {
	checkCollectionWrite(target)
	if same, ok := any(elements).(Collection[T]); ok {
		return CollectionRetainAll(target, same, false)
	}
	return filterProjection(target, elements, true)
}
func filterProjection[T, S any](target MutableCollection[T], elements Collection[S], retain bool) bool {
	// Snapshot before mutation because the source can also view target.
	keys := slices.Clone(elements.Values())
	it := ListCursor[T](target, 0)
	changed := false
	for it.HasNext() {
		v := it.Next()
		found := slices.ContainsFunc(keys, func(raw S) bool { return ObjectEquals(v, raw) })
		if found != retain {
			it.Remove()
			changed = true
		}
	}
	return changed
}
