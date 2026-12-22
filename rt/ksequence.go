package rt

import (
	"context"
	"iter"
	"reflect"
	"sync"
	"sync/atomic"
)

// KSequence keeps the two observable steps of Kotlin iteration separate.
// Acquiring an iterator may run a factory or consume a single-use right.
// Reading the first element (or a generator's body) must still wait. A plain
// iter.Seq cannot represent the former step, since iter.Pull starts on next.
type KSequence[T any] struct {
	acquire  func() iter.Seq[T]
	open     func() sequenceReader[T]
	original any
	once     bool
}

// ReferenceSequence adapts a Go sequence or a compiler-generated producer.
func ReferenceSequence[T any](s iter.Seq[T]) *KSequence[T] {
	if s == nil {
		return nil
	}
	return &KSequence[T]{acquire: func() iter.Seq[T] { return s }}
}

func (s *KSequence[T]) projectedSource() any { return s.original }

// All is the native Go boundary. Multiple calls can share the same Go
// function, but every traversal asks the Kotlin source for a new iterator.
func (s *KSequence[T]) All() iter.Seq[T] {
	if s == nil {
		return nil
	}
	return func(yield func(T) bool) { s.acquire()(yield) }
}

func (s *KSequence[T]) reader() sequenceReader[T] {
	if s.open != nil {
		return s.open()
	}
	it := SeqIterator(s.acquire())
	return sequenceReader[T]{it, it.Close}
}

func (s *KSequence[T]) Iterator() Iterator[T] { return s.reader().Iterator }

func KSeqAsIterable[T any](s *KSequence[T]) Iterable[T] { return &sequenceIterable[T]{s} }

type sequenceIterable[T any] struct{ src *KSequence[T] }

func (i *sequenceIterable[T]) Iterator() Iterator[T] { return i.src.Iterator() }

func KSequenceFromFactory[T any](factory func() Iterator[T]) *KSequence[T] {
	return readSequence(func() sequenceReader[T] { return sequenceReader[T]{Iterator: factory()} })
}

// A custom Kotlin class implementing Sequence supplies the factory itself.
func KSequenceFromIterable[T any](v Iterable[T]) *KSequence[T] {
	if isNilValue(v) {
		return nil
	}
	s := KSequenceFromFactory(v.Iterator)
	s.original = unprojected(v)
	return s
}

func KSeqOfIterable[T any](v Iterable[T]) *KSequence[T] {
	return KSequenceFromFactory(v.Iterator)
}

func NewKSequence[T any](block func(context.Context, *SequenceScope[T])) *KSequence[T] {
	seq := ReferenceSequence(NewSequence(block))
	seq.open = func() sequenceReader[T] {
		it := NewSequenceIterator(block)
		return sequenceReader[T]{it, it.release}
	}
	return seq
}

var emptySequenceHandles sync.Map
var emptySequenceIdentity struct{ marker byte }

func EmptyKSequence[T any]() *KSequence[T] {
	key := reflect.TypeFor[T]()
	if s, ok := emptySequenceHandles.Load(key); ok {
		return s.(*KSequence[T])
	}
	s := ReferenceSequence(SeqEmpty[T]())
	s.original = &emptySequenceIdentity
	actual, _ := emptySequenceHandles.LoadOrStore(key, s)
	return actual.(*KSequence[T])
}

func KSequenceOnce[T any](s *KSequence[T]) *KSequence[T] {
	if s.once {
		return s
	}
	var remaining atomic.Pointer[KSequence[T]]
	remaining.Store(s)
	claim := func() *KSequence[T] {
		if src := remaining.Swap(nil); src != nil {
			return src
		}
		panic(NewIllegalStateException(Ptr("This sequence can be consumed only once."), nil))
	}
	return &KSequence[T]{
		once:    true,
		acquire: func() iter.Seq[T] { return claim().acquire() },
		open:    func() sequenceReader[T] { return claim().reader() },
	}
}

func KIteratorSequence[T any](it Iterator[T]) *KSequence[T] {
	return KSequenceOnce(KSequenceFromFactory(func() Iterator[T] { return it }))
}

func WidenKSequence[T, S any](s *KSequence[S]) *KSequence[T] {
	if s == nil {
		return nil
	}
	return &KSequence[T]{
		original: unprojected(s), once: s.once,
		acquire: func() iter.Seq[T] { return WidenSequence[T](s.acquire()) },
		open: func() sequenceReader[T] {
			r := s.reader()
			return sequenceReader[T]{WidenIterator[T](r.Iterator), r.release}
		},
	}
}

// Operators which construct their source iterator at iterator() preserve
// that order through the pipeline. They do not evaluate an element there.
func transformSequence[T, R any](s *KSequence[T], f func(iter.Seq[T]) iter.Seq[R]) *KSequence[R] {
	return &KSequence[R]{acquire: func() iter.Seq[R] { return f(s.acquire()) }}
}

func KSeqFilter[T any](s *KSequence[T], f func(T) bool) *KSequence[T] {
	return transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqFilter(input, f) })
}
func KSeqFilterNot[T any](s *KSequence[T], f func(T) bool) *KSequence[T] {
	return transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqFilterNot(input, f) })
}
func KSeqFilterIndexed[T any](s *KSequence[T], f func(int, T) bool) *KSequence[T] {
	return transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqFilterIndexed(input, f) })
}
func KSeqTakeWhile[T any](s *KSequence[T], f func(T) bool) *KSequence[T] {
	return transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqTakeWhile(input, f) })
}
func KSeqDistinctBy[T, K any](s *KSequence[T], f func(T) K) *KSequence[T] {
	return transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqDistinctBy(input, f) })
}
