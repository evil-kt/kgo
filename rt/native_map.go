package rt

import "iter"

// Go exposes an unordered map. Keep a live reference to it at a mixed-language
// boundary. The Kotlin table continues to record the order of keys inserted by
// Kotlin. Go-only keys are visited afterwards in the order the Go iterator gives
// us. Generated stubs restrict K to scalar types with identical key equality.
type nativeMap[K, V any] interface {
	get(K) (V, bool)
	put(K, V)
	remove(K) bool
	clear()
	size() int
	visit() iter.Seq2[K, V]
}

type goMap[K comparable, V any] struct{ data map[K]V }

func (g *goMap[K, V]) get(k K) (V, bool) { v, ok := g.data[k]; return v, ok }
func (g *goMap[K, V]) put(k K, v V) {
	if g.data == nil {
		g.data = make(map[K]V)
	}
	g.data[k] = v
}
func (g *goMap[K, V]) remove(k K) bool { _, ok := g.data[k]; delete(g.data, k); return ok }
func (g *goMap[K, V]) clear()          { clear(g.data) }
func (g *goMap[K, V]) size() int       { return len(g.data) }
func (g *goMap[K, V]) visit() iter.Seq2[K, V] {
	return func(yield func(K, V) bool) {
		for k, v := range g.data {
			if !yield(k, v) {
				return
			}
		}
	}
}

// FromGoMap wraps the same map so changes on both sides remain visible. A nil
// map is empty and can be passed back as nil until the first Kotlin insertion.
func FromGoMap[K comparable, V any](data map[K]V) *HashMap[K, V] {
	m := HashMapOf[K, V]()
	// Remember the first iteration order, even for Go-created entries.
	var zero V
	for k := range data {
		m.Put(k, zero)
	}
	m.native = &goMap[K, V]{data}
	return m
}

// ToGoMap installs the backing map once, including for aliased arguments in
// the same call. The Kotlin handle remains valid if Go retains the map.
func ToGoMap[K comparable, V any](m *HashMap[K, V]) map[K]V {
	if m == nil {
		return nil
	}
	m = m.backing()
	if g, ok := m.native.(*goMap[K, V]); ok {
		return g.data
	}
	data := make(map[K]V, m.n)
	var zero V
	for i, e := range m.entries {
		if e.live {
			data[e.key] = e.val
			m.entries[i].val = zero
		}
	}
	m.native = &goMap[K, V]{data}
	return data
}
