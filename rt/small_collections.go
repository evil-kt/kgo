package rt

import (
	"reflect"
	"slices"
	"sync"
)

// An empty read-only collection has one identity per Kotlin classifier.
// Go needs a typed handle for each set of element types; handles share an
// identity token. No mutable factory or non-empty literal is interned.
type emptyIdentity struct{ kind string }

func (i *emptyIdentity) collectionKind() string   { return i.kind }
func (i *emptyIdentity) listTraits() (bool, bool) { return false, i.kind == "List" }

var emptyListIdentity = emptyIdentity{"List"}
var emptySetIdentity = emptyIdentity{"Set"}
var emptyMapIdentity = emptyIdentity{"Map"}
var emptyHandles sync.Map
var sealedSingleton = builderGate{finished: true}
var sealedEmpty = builderGate{finished: true}

func emptyHandle[T any](makeOne func() *T) *T {
	key := reflect.TypeFor[T]()
	if v, ok := emptyHandles.Load(key); ok {
		return v.(*T)
	}
	value, _ := emptyHandles.LoadOrStore(key, makeOne())
	return value.(*T)
}
func SharedEmptyList[T any]() *KList[T] {
	return emptyHandle(func() *KList[T] { return &KList[T]{gate: &sealedEmpty, data: []T{}} })
}
func SharedEmptyMap[K, V any]() *HashMap[K, V] {
	return emptyHandle(func() *HashMap[K, V] { return &HashMap[K, V]{arrayIdentity: true, gate: &sealedEmpty} })
}
func SharedEmptySet[T any]() *HashSet[T] {
	return emptyHandle(func() *HashSet[T] {
		return &HashSet[T]{m: HashMap[T, struct{}]{arrayIdentity: true, gate: &sealedEmpty}}
	})
}
func (s *HashSet[T]) identitySource() any {
	if s != nil && s.m.gate == &sealedEmpty {
		return &emptySetIdentity
	}
	return s
}
func (m *HashMap[K, V]) identitySource() any {
	if m != nil && m.gate == &sealedEmpty {
		return &emptyMapIdentity
	}
	return m
}
func (m *HashMap[K, V]) sealSingleton() {
	m.implementation = abstractHash
	m.gate = &sealedSingleton
}
func SealSingletonMap[M any](m M) M {
	if owner, ok := any(m).(interface{ sealSingleton() }); ok {
		owner.sealSingleton()
	}
	return m
}

// listOf(value) on the JVM is a singleton. The vararg overload is a
// fixed-size list, even for a spread containing just one item.
func ListLiteral[T any](source any, vararg bool) *KList[T] {
	values := ReferenceList[T](source).Values()
	if len(values) == 0 {
		return SharedEmptyList[T]()
	}
	if !vararg {
		return &KList[T]{data: values, gate: &sealedSingleton}
	}
	return ReferenceArrayListView[T](ReferenceArray(values), false)
}
func ListFromSpread[T any](values []T) *KList[T] {
	return ListLiteral[T](slices.Clone(values), true)
}

// Erased casts retain the underlying storage and the fail-fast version.
// Upcasts between statically typed lists use the direct KList adapters.
type listAccess interface {
	Len() int
	Revision() uint64
	readAny(int) any
	setAny(int, any) any
	insertAny(int, any)
	removeAtAny(int) any
}

func (l *KList[T]) readAny(i int) any {
	if reader, ok := l.backing.(interface{ readAny(int) any }); ok {
		return reader.readAny(i)
	}
	if l.nullSlot(i) {
		return nil
	}
	return Erase(l.Get(i))
}
func (l *KList[T]) setAny(i int, v any) any { return Erase(l.Set(i, Widen[T](v))) }
func (l *KList[T]) insertAny(i int, v any)  { l.Insert(i, Widen[T](v)) }
func (l *KList[T]) removeAtAny(i int) any   { return Erase(l.RemoveAt(i)) }
func (d *Deque[T]) readAny(i int) any       { return Erase(d.Get(i)) }
func (d *Deque[T]) setAny(i int, v any) any { return Erase(d.Set(i, Widen[T](v))) }
func (d *Deque[T]) insertAny(i int, v any)  { d.Insert(i, Widen[T](v)) }
func (d *Deque[T]) removeAtAny(i int) any   { return Erase(d.RemoveAt(i)) }

type listCast[T any] struct{ listAccess }

func (v *listCast[T]) Get(i int) T       { return Widen[T](v.readAny(i)) }
func (v *listCast[T]) Set(i int, x T) T  { return Widen[T](v.setAny(i, Erase(x))) }
func (v *listCast[T]) Insert(i int, x T) { v.insertAny(i, Erase(x)) }
func (v *listCast[T]) RemoveAt(i int) T  { return Widen[T](v.removeAtAny(i)) }
func (v *listCast[T]) originalList() any { return v.listAccess }

func listClassifier(target string) string {
	if target == "GoSlice" {
		return "kotlin.go.GoSlice"
	}
	return "kotlin.collections." + target
}

func CastKList[T any](source any, target string, nullable, safe bool) *KList[T] {
	if isNilValue(source) {
		if safe || nullable {
			return nil
		}
		castFail(nil, listClassifier(target))
	}
	if IsCollectionType(source, target, false) {
		if typed, ok := source.(*KList[T]); ok {
			return typed
		}
		base := originalIdentity(source)
		if base == &emptyListIdentity {
			return SharedEmptyList[T]()
		}
		if typed, ok := base.(*KList[T]); ok {
			return typed
		}
		if view, ok := base.(listAccess); ok {
			return &KList[T]{backing: &listCast[T]{view}}
		}
	}
	if safe {
		return nil
	}
	castFail(source, listClassifier(target))
	return nil
}

// Normalize absent non-null fields filled through Go APIs. Nullable
// declarations keep native nil and never use these readers.
func OrEmptyArray[T any](a *KArray[T]) *KArray[T] {
	if a == nil {
		return NewReferenceArray[T](0)
	}
	return a
}
func OrEmptyList[T any](l *KList[T]) *KList[T] {
	if l == nil {
		return SharedEmptyList[T]()
	}
	return l
}
func OrEmptyCollection[T any](items Collection[T]) Collection[T] {
	if isNilValue(items) {
		return SharedEmptyList[T]()
	}
	return items
}
func OrEmptyTable[K, V any](m *HashMap[K, V]) *HashMap[K, V] {
	if m == nil {
		return SharedEmptyMap[K, V]()
	}
	return m
}
func OrEmptySet[E any](s *HashSet[E]) *HashSet[E] {
	if s == nil {
		return SharedEmptySet[E]()
	}
	return s
}
