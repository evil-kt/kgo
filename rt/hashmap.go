// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

import (
	"iter"
	"strings"
)

// HashMap and HashSet are the Kotlin `Map` / `MutableMap` and `Set` / `MutableSet` whose keys a Go map cannot compare: a `List`, a class with its own
// `equals` / `hashCode`, a data class with a List / Double / nullable field, a Double (P-25, ADR-0043). The keys are found by `HashCode` and compared
// with `Equals` (the dynamic helpers of this package, so a class of the program decides itself and a List compares by its elements).
//
// The entries are kept in insertion order (a slice, with dead entries marked and dropped when they are more than half), the buckets map a hash to the
// indexes of its entries. Kotlin's LinkedHashMap has this order; the compiler does not promise it for the plain Go map, so a program should not
// depend on it either. Not safe for concurrent use, like a Go map.

type hashEntry[K, V any] struct {
	key  K
	val  V
	live bool
}

// HashMap is a `Map<K, V>` / `MutableMap<K, V>` with keys compared by Equals / HashCode.
type HashMap[K, V any] struct {
	overrides      *MapMethods[K, V]
	version        uint64
	implementation hashImplementation
	gate           *builderGate
	arrayIdentity  bool
	delegate       *HashMap[K, V]
	defaultValue   func(K) V
	native         nativeMap[K, V]
	entries        []hashEntry[K, V]
	buckets        map[int][]int
	n              int
}

// HashMapOf is `mapOf(a to b, ...)`, `mutableMapOf(...)`, `emptyMap()` and `HashMap()` of such keys: a later pair with an equal key replaces the value.
func HashMapOf[K, V any](pairs ...Entry[K, V]) *HashMap[K, V] {
	m := &HashMap[K, V]{buckets: make(map[int][]int, len(pairs))}
	for _, p := range pairs {
		m.Put(p.Key, p.Value)
	}
	return m
}

// The joint compiler stores lists as KList. Slices used as keys or
// values therefore have Kotlin array equality, independent of contents.
func KotlinMapOf[K, V any](pairs ...Entry[K, V]) *HashMap[K, V] {
	m := NewKotlinHashMap[K, V](true, len(pairs), 1)
	for _, entry := range pairs {
		m.Put(entry.Key, entry.Value)
	}
	return m
}
func KotlinSetOf[E any](items ...E) *HashSet[E] {
	s := NewKotlinHashSet[E](true, len(items), 1)
	for _, value := range items {
		s.Add(value)
	}
	return s
}
func (m *HashMap[K, V]) objectHash(x any) int {
	if m.arrayIdentity {
		return ObjectHash(x)
	}
	return HashCode(x)
}
func (m *HashMap[K, V]) objectEqual(a, b any) bool {
	if m.arrayIdentity {
		return ObjectEquals(a, b)
	}
	return Equals(a, b)
}

// HashMapFromPairs is the spread form of a map literal. Read each pair
// exactly once in argument order, preserving the first position on updates.
func HashMapFromPairs[K, V any](pairs []*Pair[K, V]) *HashMap[K, V] {
	result := KotlinMapOf[K, V]()
	for _, item := range pairs {
		result.Put(item.First, item.Second)
	}
	return result
}

// find is the index in entries of the live entry of key, or -1.
func (m *HashMap[K, V]) find(key K, h int) int {
	for _, i := range m.buckets[h] {
		if m.objectEqual(m.entries[i].key, key) {
			return i
		}
	}
	return -1
}

// Len is `m.size`.
func (m *HashMap[K, V]) Len() int {
	if o := m.backing().overrides; o != nil && o.Size != nil {
		return o.Size()
	}
	return m.BaseLen()
}
func (m *HashMap[K, V]) BaseLen() int {
	m = m.backing()
	if m.native != nil {
		return m.native.size()
	}
	return m.n
}

// Has is `m.containsKey(key)`.
func (m *HashMap[K, V]) Has(key K) bool {
	if o := m.backing().overrides; o != nil && o.Has != nil {
		return o.Has(key)
	}
	return m.BaseHas(key)
}
func (m *HashMap[K, V]) BaseHas(key K) bool { _, ok := m.BaseGet(key); return ok }

// Get is the value of key and whether it is there.
func (m *HashMap[K, V]) Get(key K) (V, bool) {
	if o := m.backing().overrides; o != nil && o.Get != nil {
		raw := o.Get(key)
		return Widen[V](raw), !isNilValue(raw) || m.Has(key)
	}
	return m.BaseGet(key)
}
func (m *HashMap[K, V]) BaseGet(key K) (V, bool) {
	m = m.backing()
	if m.native != nil {
		return m.native.get(key)
	}
	if i := m.find(key, m.objectHash(key)); i >= 0 {
		return m.entries[i].val, true
	}
	var zero V
	return zero, false
}

// GetRef is `m[key]` of a value that is a Go nil when null (a class reference, an interface): the value, or the zero value (nil) when the key is missing.
func (m *HashMap[K, V]) GetRef(key K) V {
	v, _ := m.Get(key)
	return v
}

// Lookup is `m[key]` of a value type: the box of the value, or nil (null) when the key is missing.
func (m *HashMap[K, V]) Lookup(key K) *V {
	if o := m.backing().overrides; o != nil && o.Get != nil {
		raw := o.Get(key)
		if isNilValue(raw) {
			return nil
		}
		return Ptr(Widen[V](raw))
	}
	if v, ok := m.Get(key); ok {
		return &v
	}
	return nil
}

// GetOrDefault is `m.getOrDefault(key, def)`.
func (m *HashMap[K, V]) GetOrDefault(key K, def V) V {
	if v, ok := m.Get(key); ok {
		return v
	}
	return def
}

// GetValue is `m.getValue(key)`: a missing key throws NoSuchElementException, as for a Go map (GetValue of this package).
func (m *HashMap[K, V]) GetValue(key K) V {
	v, ok := m.Get(key)
	if !ok {
		if m.defaultValue != nil {
			return m.defaultValue(key)
		}
		if view, ok := m.native.(*mapProjection[K, V]); ok {
			if v, supplied := view.src.defaultAny(key); supplied {
				return Widen[V](v)
			}
		}
		msg := "Key " + ToString(key) + " is missing in the map."
		panic(NewNoSuchElementException(&msg, nil))
	}
	return v
}

// Put is `m[key] = value` and `m.put(key, value)`: an equal key keeps its place and its (first) key object, Kotlin's behaviour.
func (m *HashMap[K, V]) Put(key K, value V) {
	if o := m.backing().overrides; o != nil && o.Put != nil {
		m.checkWrite()
		o.Put(key, value)
		return
	}
	m.BasePut(key, value)
}
func (m *HashMap[K, V]) BasePut(key K, value V) {
	m.checkWrite()
	m = m.backing()
	if m.native != nil {
		m.native.put(key, value)
		if _, view := m.native.(interface{ ownOrder() }); view {
			return
		}
		var zero V
		value = zero
	}
	h := m.objectHash(key)
	if i := m.find(key, h); i >= 0 {
		m.entries[i].val = value
		return
	}
	if m.buckets == nil {
		m.buckets = map[int][]int{}
	}
	m.buckets[h] = append(m.buckets[h], len(m.entries))
	m.entries = append(m.entries, hashEntry[K, V]{key: key, val: value, live: true})
	m.n++
	m.version++
}

// Remove is `m.remove(key)`: it reports whether the key was there.
func (m *HashMap[K, V]) Remove(key K) bool {
	if o := m.backing().overrides; o != nil && o.Remove != nil {
		m.checkWrite()
		existed := m.BaseHas(key)
		o.Remove(key)
		return existed
	}
	return m.BaseRemove(key)
}
func (m *HashMap[K, V]) BaseRemove(key K) bool {
	m.checkWrite()
	m = m.backing()
	var existed bool
	if m.native != nil {
		existed = m.native.remove(key)
	}
	h := m.objectHash(key)
	i := m.find(key, h)
	if i < 0 {
		return existed
	}
	b := m.buckets[h]
	for j, x := range b {
		if x == i {
			b = append(b[:j:j], b[j+1:]...)
			break
		}
	}
	if len(b) == 0 {
		delete(m.buckets, h)
	} else {
		m.buckets[h] = b
	}
	m.entries[i] = hashEntry[K, V]{}
	m.n--
	m.version++
	if len(m.entries) > 16 && m.n*2 < len(m.entries) {
		m.compact()
	}
	return m.native == nil || existed
}

// compact drops the dead entries and renumbers the buckets.
func (m *HashMap[K, V]) compact() {
	live := make([]hashEntry[K, V], 0, m.n)
	m.buckets = make(map[int][]int, m.n)
	for _, e := range m.entries {
		if !e.live {
			continue
		}
		h := m.objectHash(e.key)
		m.buckets[h] = append(m.buckets[h], len(live))
		live = append(live, e)
	}
	m.entries = live
}

// Clear is `m.clear()`.
func (m *HashMap[K, V]) Clear() {
	if o := m.backing().overrides; o != nil && o.Clear != nil {
		m.checkWrite()
		o.Clear()
		return
	}
	m.BaseClear()
}
func (m *HashMap[K, V]) BaseClear() {
	m.checkWrite()
	m = m.backing()
	if m.Len() > 0 {
		m.version++
	}
	if m.native != nil {
		m.native.clear()
	}
	m.entries = nil
	m.buckets = nil
	m.n = 0
}

// All is the loop `for ((k, v) in m)`, in insertion order.
func (m *HashMap[K, V]) All() iter.Seq2[K, V] {
	if m != nil {
		m = m.backing()
	}
	return func(yield func(K, V) bool) {
		if m == nil {
			return
		}
		// Hold the current slice across compaction during retainAll/removeAll.
		for _, e := range m.entries {
			if !e.live {
				continue
			}
			v := e.val
			if m.native != nil {
				var ok bool
				v, ok = m.native.get(e.key)
				if !ok {
					continue
				}
			}
			if !yield(e.key, v) {
				return
			}
		}
		if m.native != nil {
			for k, v := range m.native.visit() {
				if m.find(k, m.objectHash(k)) < 0 && !yield(k, v) {
					return
				}
			}
		}
	}
}

// Keys is `m.keys`: a new set (a copy, not a view).
func (m *HashMap[K, V]) Keys() *HashSet[K] {
	s := HashSetOf[K]()
	s.m.arrayIdentity = m.backing().arrayIdentity
	for k := range m.All() {
		s.Add(k)
	}
	return s
}

// Values is `m.values`: a new list of the values, never nil.
func (m *HashMap[K, V]) Values() []V {
	out := make([]V, 0, m.n)
	for _, v := range m.All() {
		out = append(out, v)
	}
	return out
}

// Entries is `m.entries`: a new list of the entries (a Kotlin Set in Kotlin), never nil.
func (m *HashMap[K, V]) Entries() []Entry[K, V] {
	out := make([]Entry[K, V], 0, m.n)
	for k, v := range m.All() {
		out = append(out, Entry[K, V]{Key: k, Value: v})
	}
	return out
}

// String is the text Kotlin prints, `{a=1, b=2}`.
func (m *HashMap[K, V]) String() string {
	var sb strings.Builder
	sb.WriteByte('{')
	first := true
	for k, v := range m.All() {
		if !first {
			sb.WriteString(", ")
		}
		first = false
		sb.WriteString(collectionMember(m, k, "(this Map)"))
		sb.WriteByte('=')
		sb.WriteString(collectionMember(m, v, "(this Map)"))
	}
	sb.WriteByte('}')
	return sb.String()
}

// Equals is `m == other`: the same keys (by Equals) with equal values. A Go map of the same Kotlin type is no HashMap, so it is never equal.
func (m *HashMap[K, V]) Equals(other any) bool {
	if typed, ok := other.(*HashMap[K, V]); ok && m == typed {
		return true
	}
	o, ok := other.(mapAccess)
	if !ok || m == nil || isNilValue(o) || m.Len() != o.Len() {
		return false
	}
	for k, v := range m.All() {
		x, found := o.lookupAny(k)
		if !found || !m.backing().objectEqual(Erase(v), x) {
			return false
		}
	}
	return true
}

// HashCode is Kotlin's `Map.hashCode()`: the sum of the hashes of the entries, each the xor of the hash of its key and of its value.
func (m *HashMap[K, V]) HashCode() int {
	h := 0
	for k, v := range m.All() {
		h += m.backing().objectHash(k) ^ m.backing().objectHash(v)
	}
	return int(int32(h))
}

// HashSet is a `Set<E>` / `MutableSet<E>` with elements compared by Equals / HashCode.
type HashSet[E any] struct {
	overrides *CollectionMethods[E]
	view      *setView[E]
	m         HashMap[E, struct{}]
}

// HashSetOf is `setOf(a, b)`, `mutableSetOf(...)`, `emptySet()` and `HashSet()` of such elements: the first of equal elements is kept.
func HashSetOf[E any](elements ...E) *HashSet[E] {
	s := &HashSet[E]{}
	for _, e := range elements {
		s.Add(e)
	}
	return s
}

// Len is `s.size`.
func (s *HashSet[E]) Len() int {
	if o := s.overrides; o != nil && o.Size != nil {
		return o.Size()
	}
	return s.BaseLen()
}
func (s *HashSet[E]) BaseLen() int {
	if s.view != nil {
		return s.view.size()
	}
	return s.m.n
}

// Has is `x in s` and `s.contains(x)`.
func (s *HashSet[E]) Has(e E) bool {
	if o := s.overrides; o != nil && o.Contains != nil {
		return o.Contains(e)
	}
	return s.BaseHas(e)
}
func (s *HashSet[E]) BaseHas(e E) bool {
	if s.view != nil {
		return s.view.contains(e)
	}
	return s.m.Has(e)
}

// Add is `s.add(e)`: true when the element was not there.
func (s *HashSet[E]) Add(e E) bool {
	if o := s.overrides; o != nil && o.Add != nil {
		s.checkWrite()
		return o.Add(e)
	}
	return s.BaseAdd(e)
}
func (s *HashSet[E]) BaseAdd(e E) bool {
	s.checkWrite()
	if s.view != nil {
		if s.view.add != nil {
			return s.view.add(e)
		}
		panic(NewUnsupportedOperationException(nil, nil))
	}
	if s.m.Has(e) {
		return false
	}
	s.m.Put(e, struct{}{})
	return true
}

// Remove is `s.remove(e)`: true when the element was there.
func (s *HashSet[E]) Remove(e E) bool {
	if o := s.overrides; o != nil && o.Remove != nil {
		s.checkWrite()
		return o.Remove(e)
	}
	return s.BaseRemove(e)
}
func (s *HashSet[E]) BaseRemove(e E) bool {
	s.checkWrite()
	if s.view != nil {
		return s.view.remove(e)
	}
	return s.m.Remove(e)
}

// Clear is `s.clear()`.
func (s *HashSet[E]) Clear() {
	if o := s.overrides; o != nil && o.Clear != nil {
		s.checkWrite()
		o.Clear()
		return
	}
	s.BaseClear()
}
func (s *HashSet[E]) BaseClear() {
	s.checkWrite()
	if s.view != nil {
		s.view.clear()
		return
	}
	s.m.Clear()
}

// All is the loop `for (x in s)`, in insertion order.
func (s *HashSet[E]) All() iter.Seq[E] {
	return func(yield func(E) bool) {
		if s == nil {
			return
		}
		if s.view != nil {
			s.view.all(yield)
			return
		}
		for k := range s.m.All() {
			if !yield(k) {
				return
			}
		}
	}
}

// String is the text Kotlin prints, `[a, b]`.
func (s *HashSet[E]) String() string {
	var sb strings.Builder
	sb.WriteByte('[')
	first := true
	for e := range s.All() {
		if !first {
			sb.WriteString(", ")
		}
		first = false
		sb.WriteString(collectionMember(s, e, "(this Collection)"))
	}
	sb.WriteByte(']')
	return sb.String()
}

// Equals is `s == other`: the same elements.
func (s *HashSet[E]) Equals(other any) bool {
	if typed, ok := other.(*HashSet[E]); ok && s == typed {
		return true
	}
	o, ok := other.(setAccess)
	if !ok || s == nil || isNilValue(o) || s.Len() != o.Len() {
		return false
	}
	for e := range s.All() {
		if !o.hasAny(e) {
			return false
		}
	}
	return true
}

// HashCode is Kotlin's `Set.hashCode()`: the sum of the hashes of the elements.
func (s *HashSet[E]) HashCode() int {
	h := 0
	for e := range s.All() {
		h += s.m.objectHash(e)
	}
	return int(int32(h))
}

// Copy and the iterable views preserve insertion order. Replacing a value
// keeps its original position, while remove followed by put appends.
func (m *HashMap[K, V]) Copy() *HashMap[K, V] {
	out := HashMapOf[K, V]()
	out.arrayIdentity = m.backing().arrayIdentity
	for k, v := range m.All() {
		out.Put(k, v)
	}
	return out
}
func (m *HashMap[K, V]) Sequence() iter.Seq[Entry[K, V]] {
	return func(yield func(Entry[K, V]) bool) {
		for k, v := range m.All() {
			if !yield(Entry[K, V]{Key: k, Value: v}) {
				return
			}
		}
	}
}
func (m *HashMap[K, V]) Iterator() Iterator[Entry[K, V]] { return ArrayIterator(m.Entries()) }
func (s *HashSet[T]) Values() []T {
	out := make([]T, 0, s.Len())
	for x := range s.All() {
		out = append(out, x)
	}
	return out
}
func (s *HashSet[T]) Sorted() []T           { out := s.Values(); SortInPlace(out); return out }
func (s *HashSet[T]) Iterator() Iterator[T] { return s.collectionCursor(0) }
