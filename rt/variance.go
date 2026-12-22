package rt

import (
	"iter"
	"reflect"
	"sync"
)

// ClassView is embedded in final, covariant Kotlin carriers whose fields
// are all immutable reads of their type parameter. No user initializer or
// constructor is invoked when adapting one carrier to another.
type ClassView struct{ original any }

func (v *ClassView) projectedSource() any { return v.original }

type projectedSource interface{ projectedSource() any }

func unprojected(v any) any {
	if c, ok := v.(projectedSource); ok && !isNilValue(v) {
		if original := c.projectedSource(); original != nil {
			return original
		}
	}
	return v
}

func ProjectClass[D interface{ KgoView(ClassView, []T) D }, T, S any](source interface{ KgoValues() []S }, adapt func(S) T) D {
	var zero D
	if isNilValue(source) {
		return zero
	}
	origin := unprojected(source)
	if same, ok := origin.(D); ok {
		return same
	}
	fields := source.KgoValues()
	out := make([]T, len(fields))
	for i, x := range fields {
		out[i] = adapt(x)
	}
	return zero.KgoView(ClassView{origin}, out)
}

// A ListIterator<*> is the same cursor, including after next/previous on
// its typed alias. The view cannot insert or replace an unknown type.
func WidenCursor[T, S any](src *Cursor[S]) *Cursor[T] {
	if src == nil {
		return nil
	}
	return &Cursor[T]{cursorPosition: src.cursorPosition, version: src.version, size: src.size,
		read: func(i int) T { return Widen[T](src.read(i)) }, remove: src.remove, original: src}
}
func (c *Cursor[T]) identitySource() any {
	if c != nil && c.original != nil {
		return c.original
	}
	return c
}
func WidenSequence[T, S any](src iter.Seq[S]) iter.Seq[T] {
	if src == nil {
		return nil
	}
	return func(yield func(T) bool) {
		for v := range src {
			if !yield(Widen[T](v)) {
				return
			}
		}
	}
}

// Empty Kotlin sequences have a stable identity. Store a single typed
// function for each Go instantiation rather than a new closure per call.
var emptySequences sync.Map

func EmptySequence[T any]() iter.Seq[T] {
	key := reflect.TypeFor[T]()
	if seq, ok := emptySequences.Load(key); ok {
		return seq.(iter.Seq[T])
	}
	seq, _ := emptySequences.LoadOrStore(key, iter.Seq[T](func(func(T) bool) {}))
	return seq.(iter.Seq[T])
}
