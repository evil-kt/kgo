package rt

import (
	"iter"
	"slices"
	"sync/atomic"
)

type seqIterable[T any] struct{ source iter.Seq[T] }

func (s seqIterable[T]) Iterator() Iterator[T]       { return SeqIterator(s.source) }
func SeqAsIterable[T any](s iter.Seq[T]) Iterable[T] { return seqIterable[T]{s} }
func SeqOnce[T any](s iter.Seq[T]) iter.Seq[T] {
	var started atomic.Bool
	return func(yield func(T) bool) {
		if !started.CompareAndSwap(false, true) {
			panic(NewIllegalStateException(Ptr("This sequence can be consumed only once."), nil))
		}
		s(yield)
	}
}
func IteratorSequence[T any](it Iterator[T]) iter.Seq[T] {
	return SeqOnce(func(yield func(T) bool) {
		for it.HasNext() {
			if !yield(it.Next()) {
				return
			}
		}
	})
}
func SeqFromFactory[T any](source func() Iterator[T]) iter.Seq[T] {
	return func(yield func(T) bool) { IteratorSequence(source())(yield) }
}
func SeqIfEmpty[T any](s iter.Seq[T], alt func() iter.Seq[T]) iter.Seq[T] {
	return func(yield func(T) bool) {
		empty := true
		s(func(x T) bool { empty = false; return yield(x) })
		if empty {
			alt()(yield)
		}
	}
}
func SeqRunningFold[T, R any](s iter.Seq[T], initial R, op func(int, R, T) R) iter.Seq[R] {
	return func(yield func(R) bool) {
		if !yield(initial) {
			return
		}
		acc, i := initial, 0
		s(func(x T) bool { acc = op(i, acc, x); i++; return yield(acc) })
	}
}
func SeqRunningReduce[T any](s iter.Seq[T], op func(int, T, T) T) iter.Seq[T] {
	return func(yield func(T) bool) {
		var acc T
		i := 0
		s(func(x T) bool {
			if i == 0 {
				acc = x
			} else {
				acc = op(i, acc, x)
			}
			i++
			return yield(acc)
		})
	}
}
func SeqFilterIndexed[T any](s iter.Seq[T], pred func(int, T) bool) iter.Seq[T] {
	return func(yield func(T) bool) {
		i := 0
		s(func(x T) bool { keep := pred(i, x); i++; return !keep || yield(x) })
	}
}
func SeqDistinctBy[T, K any](s iter.Seq[T], selector func(T) K) iter.Seq[T] {
	return func(yield func(T) bool) {
		seen := HashSetOf[K]()
		s(func(x T) bool { return !seen.Add(selector(x)) || yield(x) })
	}
}
func SeqPlus[T any](a, b iter.Seq[T]) iter.Seq[T] {
	return func(yield func(T) bool) {
		for v := range a {
			if !yield(v) {
				return
			}
		}
		for v := range b {
			if !yield(v) {
				return
			}
		}
	}
}
func SeqAppend[T any](a iter.Seq[T], v T) iter.Seq[T] { return SeqPlus(a, slices.Values([]T{v})) }
func SeqMinus[T any](s iter.Seq[T], x T) iter.Seq[T] {
	return func(yield func(T) bool) {
		found := false
		for v := range s {
			if !found && Equals(v, x) {
				found = true
				continue
			}
			if !yield(v) {
				return
			}
		}
	}
}
func SeqDifference[T any](s iter.Seq[T], other iter.Seq[T]) iter.Seq[T] {
	return func(yield func(T) bool) {
		excluded := HashSetOf[T]()
		for v := range other {
			excluded.Add(v)
		}
		for v := range s {
			if !excluded.Has(v) && !yield(v) {
				return
			}
		}
	}
}
func SeqShuffle[T any](s iter.Seq[T], rng RandomSource) iter.Seq[T] {
	return func(yield func(T) bool) {
		values := SeqToList(s)
		for i := len(values) - 1; i >= 0; i-- {
			j := rng.IntRange(0, i+1)
			v := values[j]
			values[j] = values[i]
			if !yield(v) {
				return
			}
		}
	}
}
func SeqWindowed[T any](s iter.Seq[T], size, step int, partial bool) iter.Seq[[]T] {
	if size <= 0 || step <= 0 {
		panic(NewIllegalArgumentException(Ptr("size and step must be positive"), nil))
	}
	return func(yield func([]T) bool) {
		buffer := make([]T, 0, min(1024, size))
		skip := 0
		for v := range s {
			if skip > 0 {
				skip--
				continue
			}
			buffer = append(buffer, v)
			if len(buffer) < size {
				continue
			}
			if !yield(slices.Clone(buffer)) {
				return
			}
			if step >= len(buffer) {
				skip = step - len(buffer)
				buffer = buffer[:0]
			} else {
				buffer = buffer[step:]
			}
		}
		for partial && len(buffer) > 0 {
			if !yield(slices.Clone(buffer)) || step >= len(buffer) {
				break
			}
			buffer = buffer[step:]
		}
	}
}
func SeqZipNext[T, R any](s iter.Seq[T], fn func(T, T) R) iter.Seq[R] {
	return func(yield func(R) bool) {
		var last T
		have := false
		for x := range s {
			if have && !yield(fn(last, x)) {
				return
			}
			last, have = x, true
		}
	}
}
func SeqOnEachIndexed[T any](s iter.Seq[T], fn func(int, T)) iter.Seq[T] {
	return SeqMapIndexed(s, func(i int, v T) T { fn(i, v); return v })
}
func SeqSortWith[T any](s iter.Seq[T], cmp Comparator[T]) iter.Seq[T] {
	return func(yield func(T) bool) {
		a := SeqToList(s)
		slices.SortStableFunc(a, cmp.Compare)
		for _, v := range a {
			if !yield(v) {
				return
			}
		}
	}
}
