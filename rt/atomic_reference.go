package rt

// The reference classes keep their own Kotlin identity even when the
// element type is Int, Long or Boolean. A star projection reads and updates
// the same cell. It never copies the current value into a second atomic.
type AtomicReference[T any] struct{ cell *Atomic[any] }

func NewAtomicReference[T any](value T) *AtomicReference[T] {
	return &AtomicReference[T]{NewAtomic[any](value)}
}
func (*AtomicReference[T]) kotlinClassName() string {
	return "kotlin.concurrent.atomics.AtomicReference"
}
func (r *AtomicReference[T]) atomicStorage() *Atomic[any] { return r.cell }
func (r *AtomicReference[T]) identitySource() any         { return r.cell }
func (*AtomicReference[T]) projectElements(source any) (any, bool) {
	if r, ok := source.(interface{ atomicStorage() *Atomic[any] }); ok && !isNilValue(r) {
		return &AtomicReference[T]{r.atomicStorage()}, true
	}
	return nil, false
}
func (r *AtomicReference[T]) Load() T                        { return Widen[T](r.cell.Load()) }
func (r *AtomicReference[T]) Store(value T)                  { r.cell.Store(value) }
func (r *AtomicReference[T]) Exchange(value T) T             { return Widen[T](r.cell.Exchange(value)) }
func (r *AtomicReference[T]) CompareAndSet(old, next T) bool { return r.cell.CompareAndSet(old, next) }
func (r *AtomicReference[T]) CompareAndExchange(old, next T) T {
	return Widen[T](r.cell.CompareAndExchange(old, next))
}
func (r *AtomicReference[T]) String() string { return r.cell.String() }

type AtomicReferenceArray[T any] struct{ storage *AtomicArray[any] }

func NewAtomicReferenceArray[T any](a []T) *AtomicReferenceArray[T] {
	storage := &AtomicArray[any]{cells: make([]Atomic[any], len(a))}
	for i, item := range a {
		storage.cells[i].Store(item)
	}
	return &AtomicReferenceArray[T]{storage}
}
func (*AtomicReferenceArray[T]) kotlinClassName() string {
	return "kotlin.concurrent.atomics.AtomicArray"
}
func (r *AtomicReferenceArray[T]) atomicArrayStorage() *AtomicArray[any] { return r.storage }
func (r *AtomicReferenceArray[T]) identitySource() any                   { return r.storage }
func (*AtomicReferenceArray[T]) projectElements(source any) (any, bool) {
	if r, ok := source.(interface{ atomicArrayStorage() *AtomicArray[any] }); ok && !isNilValue(r) {
		return &AtomicReferenceArray[T]{r.atomicArrayStorage()}, true
	}
	return nil, false
}
func (r *AtomicReferenceArray[T]) Size() int { return r.storage.Size() }
func (r *AtomicReferenceArray[T]) At(i int) *AtomicReference[T] {
	return &AtomicReference[T]{r.storage.At(i)}
}
func (r *AtomicReferenceArray[T]) String() string { return r.storage.String() }

func (*Atomic[T]) kotlinClassName() string {
	var x T
	switch any(x).(type) {
	case int:
		return "kotlin.concurrent.atomics.AtomicInt"
	case int64:
		return "kotlin.concurrent.atomics.AtomicLong"
	case bool:
		return "kotlin.concurrent.atomics.AtomicBoolean"
	}
	return "kotlin.concurrent.atomics.AtomicReference"
}
func (*AtomicArray[T]) kotlinClassName() string {
	var x T
	switch any(x).(type) {
	case int:
		return "kotlin.concurrent.atomics.AtomicIntArray"
	case int64:
		return "kotlin.concurrent.atomics.AtomicLongArray"
	}
	return "kotlin.concurrent.atomics.AtomicArray"
}
