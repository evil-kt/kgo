package rt

import (
	"context"
	"iter"
)

// A sequence can lend us the caller's iterator (asSequence) or create an
// owned pull adapter. Short-circuiting must stop only the latter. In
// particular a user's Close method is not part of Kotlin's Iterator API.
type sequenceReader[T any] struct {
	Iterator[T]
	release func()
}

func (r sequenceReader[T]) close() {
	if r.release != nil {
		r.release()
	}
}

func (r sequenceReader[T]) visit(yield func(T) bool) {
	defer r.close()
	for r.HasNext() {
		if !yield(r.Next()) {
			return
		}
	}
}

func readSequence[T any](open func() sequenceReader[T]) *KSequence[T] {
	return &KSequence[T]{open: open, acquire: func() iter.Seq[T] { return open().visit }}
}

// A transformation's hasNext and next are distinct operations. Mapping,
// indexing and observing belong to next. A filter may still need to look
// at elements when asked for availability.
type sequenceCursor[T any] struct {
	hasNext func() bool
	next    func() T
	release func()
}

func newSequenceCursor[T any](hasNext func() bool, next func() T, release func()) sequenceReader[T] {
	c := &sequenceCursor[T]{hasNext, next, release}
	return sequenceReader[T]{c, c.Close}
}

func (c *sequenceCursor[T]) HasNext() bool { return c.hasNext != nil && c.hasNext() }
func (c *sequenceCursor[T]) Next() T {
	if c.next == nil {
		panic(NewNoSuchElementException(nil, nil))
	}
	return c.next()
}
func (c *sequenceCursor[T]) Close() {
	release := c.release
	c.hasNext, c.next, c.release = nil, nil, nil
	if release != nil {
		release()
	}
}

// SeqAny is the native iter.Seq variant. KSeqAny preserves the separate
// availability check for Kotlin factories and transformations.
func SeqAny[T any](source iter.Seq[T]) bool {
	for range source {
		return true
	}
	return false
}
func KSeqAny[T any](s *KSequence[T]) bool {
	r := s.reader()
	defer r.close()
	return r.HasNext()
}

func KSeqMap[T, R any](s *KSequence[T], f func(T) R) *KSequence[R] {
	result := transformSequence(s, func(input iter.Seq[T]) iter.Seq[R] { return SeqMap(input, f) })
	result.open = func() sequenceReader[R] {
		r := s.reader()
		return newSequenceCursor(r.HasNext, func() R { return f(r.Next()) }, r.release)
	}
	return result
}

func KSeqMapIndexed[T, R any](s *KSequence[T], f func(int, T) R) *KSequence[R] {
	result := transformSequence(s, func(input iter.Seq[T]) iter.Seq[R] { return SeqMapIndexed(input, f) })
	result.open = func() sequenceReader[R] {
		r := s.reader()
		index := 0
		return newSequenceCursor(r.HasNext, func() R {
			i := index
			if i > 2147483647 {
				panic(NewArithmeticException(Ptr("Index overflow has happened."), nil))
			}
			index++
			return f(i, r.Next())
		}, r.release)
	}
	return result
}

func KSeqOnEach[T any](s *KSequence[T], f func(T)) *KSequence[T] {
	return KSeqMap(s, func(v T) T { f(v); return v })
}
func KSeqOnEachIndexed[T any](s *KSequence[T], f func(int, T)) *KSequence[T] {
	return KSeqMapIndexed(s, func(i int, v T) T { f(i, v); return v })
}
func KSeqIndexedValues[T any](s *KSequence[T]) *KSequence[*IndexedValue[T]] {
	return KSeqMapIndexed(s, func(i int, v T) *IndexedValue[T] { return &IndexedValue[T]{Index: i, Value: v} })
}

func KSeqTake[T any](s *KSequence[T], n int) *KSequence[T] {
	requireCount(n)
	if n == 0 {
		return EmptyKSequence[T]()
	}
	result := transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqTake(input, n) })
	result.open = func() sequenceReader[T] {
		r := s.reader()
		left := n
		return newSequenceCursor(func() bool { return left > 0 && r.HasNext() }, func() T {
			if left == 0 {
				panic(NewNoSuchElementException(nil, nil))
			}
			left--
			return r.Next()
		}, r.release)
	}
	return result
}

func KSeqDrop[T any](s *KSequence[T], n int) *KSequence[T] {
	requireCount(n)
	if n == 0 {
		return s
	}
	result := transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqDrop(input, n) })
	result.open = func() sequenceReader[T] {
		r := s.reader()
		left := n
		skip := func() {
			for left > 0 && r.HasNext() {
				r.Next()
				left--
			}
		}
		return newSequenceCursor(func() bool { skip(); return r.HasNext() }, func() T { skip(); return r.Next() }, r.release)
	}
	return result
}

func KSeqDropWhile[T any](s *KSequence[T], f func(T) bool) *KSequence[T] {
	result := transformSequence(s, func(input iter.Seq[T]) iter.Seq[T] { return SeqDropWhile(input, f) })
	result.open = func() sequenceReader[T] {
		r := s.reader()
		var value T
		started, ready := false, false
		skip := func() {
			if started {
				return
			}
			for r.HasNext() {
				item := r.Next()
				if !f(item) {
					value, ready = item, true
					break
				}
			}
			started = true
		}
		return newSequenceCursor(func() bool { skip(); return ready || r.HasNext() }, func() T {
			skip()
			if !ready {
				return r.Next()
			}
			item := value
			var zero T
			value, ready = zero, false
			return item
		}, r.release)
	}
	return result
}

func KSeqFlatMap[T, R any](s *KSequence[T], f func(T) *KSequence[R]) *KSequence[R] {
	result := transformSequence(s, func(input iter.Seq[T]) iter.Seq[R] {
		return SeqFlatMap(input, func(x T) iter.Seq[R] { return f(x).All() })
	})
	result.open = func() sequenceReader[R] {
		outer := s.reader()
		var inner sequenceReader[R]
		ready := func() bool {
			for inner.Iterator == nil || !inner.HasNext() {
				inner.close()
				inner = sequenceReader[R]{}
				if !outer.HasNext() {
					return false
				}
				inner = f(outer.Next()).reader()
			}
			return true
		}
		return newSequenceCursor(ready, func() R {
			if !ready() {
				panic(NewNoSuchElementException(nil, nil))
			}
			return inner.Next()
		}, func() { defer outer.close(); inner.close() })
	}
	return result
}
func KSeqFlatten[T any](s *KSequence[*KSequence[T]]) *KSequence[T] {
	return KSeqFlatMap(s, func(inner *KSequence[T]) *KSequence[T] { return inner })
}

func KSeqZip[T, R any](a *KSequence[T], b *KSequence[R]) *KSequence[*Pair[T, R]] {
	return KSeqZipWith(a, b, func(x T, y R) *Pair[T, R] { return &Pair[T, R]{First: x, Second: y} })
}
func KSeqZipWith[T, R, V any](a *KSequence[T], b *KSequence[R], f func(T, R) V) *KSequence[V] {
	// Acquire in source order. Never request the next value of the
	// longer input before checking availability on both sides.
	return readSequence(func() sequenceReader[V] {
		left := a.reader()
		ok := false
		defer func() {
			if !ok {
				left.close()
			}
		}()
		right := b.reader()
		ok = true
		return newSequenceCursor(func() bool { return left.HasNext() && right.HasNext() }, func() V {
			return f(left.Next(), right.Next())
		}, func() { defer left.close(); right.close() })
	})
}

func KSeqIfEmpty[T any](s *KSequence[T], alt func() *KSequence[T]) *KSequence[T] {
	// Kotlin's ifEmpty is a sequence builder: it does not even acquire
	// the original iterator until the first pull.
	return NewKSequence(func(ctx context.Context, scope *SequenceScope[T]) {
		r := s.reader()
		if r.hasElement() {
			scope.yieldReader(ctx, r)
		} else {
			scope.YieldSequence(ctx, alt())
		}
	})
}

// Release a newly opened source on exhaustion or a throwing hasNext.
func (r sequenceReader[T]) hasElement() (ok bool) {
	defer func() {
		if !ok {
			r.close()
		}
	}()
	return r.HasNext()
}

func KSeqPlus[T any](left, right *KSequence[T]) *KSequence[T] {
	return KSeqFlatten(KSequenceFromFactory(func() Iterator[*KSequence[T]] {
		return SliceIterable[*KSequence[T]]{left, right}.Iterator()
	}))
}
func KSeqAppend[T any](s *KSequence[T], v T) *KSequence[T] {
	return KSeqPlus(s, KSequenceFromFactory(func() Iterator[T] { return SliceIterable[T]{v}.Iterator() }))
}
