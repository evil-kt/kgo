package rt

import (
	"reflect"
	"sync/atomic"
)

// Each published cell is immutable. CAS compares the observed cell as well
// as the expected Kotlin value, including for nullable reference types.
type atomicCell[T any] struct{ value T }
type Atomic[T any] struct{ cell atomic.Pointer[atomicCell[T]] }
type AtomicInt = Atomic[int]
type AtomicLong = Atomic[int64]
type AtomicBoolean = Atomic[bool]

func NewAtomic[T any](v T) *Atomic[T] {
	a := new(Atomic[T])
	a.Store(v)
	return a
}
func (a *Atomic[T]) Load() T        { return a.cell.Load().value }
func (a *Atomic[T]) Store(v T)      { a.cell.Store(&atomicCell[T]{v}) }
func (a *Atomic[T]) Exchange(v T) T { return a.cell.Swap(&atomicCell[T]{v}).value }

// SameReference is Kotlin reference identity on the target carriers.
func SameReference(a, b any) bool {
	if isNilValue(a) || isNilValue(b) {
		return isNilValue(a) && isNilValue(b)
	}
	return referenceIdentity(a, b)
}
func originalIdentity(v any) any {
	v = unprojected(v)
	for !isNilValue(v) {
		switch item := v.(type) {
		case viewOf:
			v = item.viewSource()
		case interface{ identitySource() any }:
			next := item.identitySource()
			if next == v {
				return v
			}
			v = next
		default:
			return v
		}
	}
	return nil
}
func referenceIdentity(a, b any) bool {
	a, b = originalIdentity(a), originalIdentity(b)
	if a == nil || b == nil {
		return a == nil && b == nil
	}
	// Reboxing a native slice for a different List projection must not
	// change which header it refers to. Never conflate a slice and Array.
	if l, ok := a.(interface{ sliceHeader() sliceHeader }); ok {
		if left := l.sliceHeader(); left != nil {
			right := headerOf(b)
			if right == nil {
				return false
			}
			x, y := reflect.ValueOf(left.nativeSlice()), reflect.ValueOf(right.nativeSlice())
			return x.Type() == y.Type() && x.Pointer() == y.Pointer() && x.Len() == y.Len() && x.Cap() == y.Cap()
		}
	}
	if left, ok := a.(tupleObject); ok {
		right, ok := b.(tupleObject)
		return ok && (a == b || left.tupleIdentity() == right.tupleIdentity())
	}
	x, y := reflect.ValueOf(a), reflect.ValueOf(b)
	if x.Type() != y.Type() {
		return false
	}
	if x.Comparable() && y.Comparable() {
		return a == b
	}
	switch x.Kind() {
	case reflect.Slice:
		return x.Pointer() == y.Pointer() && x.Len() == y.Len()
	case reflect.Map, reflect.Pointer, reflect.Chan:
		return x.Pointer() == y.Pointer()
	case reflect.Func:
		// Value.Pointer only identifies the code, not captured state.
		return x == y
	}
	return false
}
func (a *Atomic[T]) compare(expected, next T) (T, bool) {
	for {
		seen := a.cell.Load()
		if !referenceIdentity(seen.value, expected) {
			return seen.value, false
		}
		if a.cell.CompareAndSwap(seen, &atomicCell[T]{next}) {
			return seen.value, true
		}
	}
}
func (a *Atomic[T]) CompareAndSet(expected, next T) bool {
	_, ok := a.compare(expected, next)
	return ok
}
func (a *Atomic[T]) CompareAndExchange(expected, next T) T {
	old, _ := a.compare(expected, next)
	return old
}
func (a *Atomic[T]) FetchUpdate(op func(T) T, after bool) T {
	for {
		old := a.cell.Load()
		next := op(old.value)
		if a.cell.CompareAndSwap(old, &atomicCell[T]{next}) {
			if after {
				return next
			}
			return old.value
		}
	}
}
func (a *Atomic[T]) Update(op func(T) T) { a.FetchUpdate(op, false) }
func (a *Atomic[T]) String() string      { return ToString(a.Load()) }
func AtomicAdd[T int | int64](a *Atomic[T], delta T, after bool) T {
	return a.FetchUpdate(func(x T) T {
		result := x + delta
		if _, narrow := any(x).(int); narrow {
			return T(int32(result))
		}
		return result
	}, after)
}
func AtomicAdjust[T int | int64](a *Atomic[T], delta T) { AtomicAdd(a, delta, false) }

type AtomicArray[T any] struct{ cells []Atomic[T] }
type AtomicIntArray = AtomicArray[int]
type AtomicLongArray = AtomicArray[int64]

// A negative Kotlin array size throws at runtime, including a literal.
// Keep the length out of a Go make expression at the call site.
func NewAtomicSized[T any](size int) *AtomicArray[T] {
	result := &AtomicArray[T]{cells: make([]Atomic[T], ArraySize(size))}
	// Published cells are immutable. Every position owns an independent
	// pointer and replaces it on its first write.
	initial := new(atomicCell[T])
	for i := range result.cells {
		result.cells[i].cell.Store(initial)
	}
	return result
}

func NewAtomicArray[T any](values []T) *AtomicArray[T] {
	a := &AtomicArray[T]{cells: make([]Atomic[T], len(values))}
	for i, v := range values {
		a.cells[i].Store(v)
	}
	return a
}
func (a *AtomicArray[T]) At(index int) *Atomic[T] {
	if index < 0 || index >= len(a.cells) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return &a.cells[index]
}
func (a *AtomicArray[T]) Size() int { return len(a.cells) }
func (a *AtomicArray[T]) String() string {
	xs := make([]T, len(a.cells))
	for i := range xs {
		xs[i] = a.cells[i].Load()
	}
	return CollectionText(xs)
}
