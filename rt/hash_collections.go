package rt

// A shared storage type does not make every collection a HashMap or
// HashSet. In particular, subviews, abstract classes, and map defaults
// have different class identities. Linked classes are also hash classes.
type hashImplementation uint8

const (
	abstractHash hashImplementation = iota
	plainHash
	linkedHash
)

func (m *HashMap[K, V]) hashImplementation() hashImplementation { return m.implementation }
func (s *HashSet[E]) hashImplementation() hashImplementation    { return s.m.implementation }

func NewKotlinHashMap[K, V any](linked bool, capacity int, factor float32) *HashMap[K, V] {
	if capacity < 0 {
		panic(NewIllegalArgumentException(Ptr("Illegal initial capacity: "+ToString(capacity)), nil))
	}
	if !(factor > 0) {
		panic(NewIllegalArgumentException(Ptr("Illegal load factor: "+ToString(factor)), nil))
	}
	kind := plainHash
	if linked {
		kind = linkedHash
	}
	// As on the JVM, capacity is a hint. Large hints should not commit
	// unbounded native memory for an otherwise empty table.
	m := &HashMap[K, V]{arrayIdentity: true, implementation: kind}
	if capacity > 0 && capacity <= 4096 {
		m.entries = make([]hashEntry[K, V], 0, capacity)
	}
	return m
}
func NewKotlinHashSet[E any](linked bool, capacity int, factor float32) *HashSet[E] {
	return &HashSet[E]{m: *NewKotlinHashMap[E, struct{}](linked, capacity, factor)}
}
func CopyKotlinHashMap[K, V, SK, SV any](linked bool, original *HashMap[SK, SV]) *HashMap[K, V] {
	result := NewKotlinHashMap[K, V](linked, original.Len(), 1)
	for key, value := range original.All() {
		result.Put(Widen[K](key), Widen[V](value))
	}
	return result
}
func CopyKotlinHashSet[E any](linked bool, elements any) *HashSet[E] {
	result := NewKotlinHashSet[E](linked, 0, 1)
	if values, ok := elements.([]E); ok {
		for _, value := range values {
			result.Add(value)
		}
		return result
	}
	for it := IteratorOf[E](elements); it.HasNext(); {
		result.Add(it.Next())
	}
	return result
}
func KotlinHashSetOf[E any](items ...E) *HashSet[E] {
	result := NewKotlinHashSet[E](false, len(items), 1)
	for _, item := range items {
		result.Add(item)
	}
	return result
}
func KotlinReadOnlyMapOf[K, V any](pairs ...Entry[K, V]) *HashMap[K, V] {
	if len(pairs) == 0 {
		return SharedEmptyMap[K, V]()
	}
	m := KotlinMapOf(pairs...)
	if len(pairs) == 1 {
		m.sealSingleton()
	}
	return m
}
func KotlinReadOnlySetOf[E any](items ...E) *HashSet[E] {
	if len(items) == 0 {
		return SharedEmptySet[E]()
	}
	s := KotlinSetOf(items...)
	if len(items) == 1 {
		s.m.sealSingleton()
	}
	return s
}
func KotlinReadOnlyMapFromPairs[K, V any](pairs []*Pair[K, V]) *HashMap[K, V] {
	if len(pairs) == 0 {
		return SharedEmptyMap[K, V]()
	}
	return HashMapFromPairs(pairs)
}

func CheckedHashClass(value any, target string, nullable, safe bool) any {
	if IsCollectionType(value, target, nullable) {
		return value
	}
	if safe {
		return nil
	}
	if isNullCollection(value) {
		castFail(nil, "kotlin.collections."+target)
	}
	castFail(value, "kotlin.collections."+target)
	return nil
}
