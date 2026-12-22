package rt

import (
	"context"
	"iter"
	"runtime"
)

// SequenceScope is a pull consumer of the same stackless frames used by
// suspend functions. Merely creating a sequence does not execute its builder.
type SequenceScope[T any] struct {
	loop        *eventLoop
	parked      *suspension
	delegate    sequenceReader[T]
	value       T
	ready, done bool
	failure     any
}

func NewSequenceIterator[T any](block func(context.Context, *SequenceScope[T])) *SequenceScope[T] {
	s := &SequenceScope[T]{loop: newEventLoop()}
	f := newFrame(context.Background(), s.loop, func(f *Frame) {
		block(f, s)
		f.Then(1, f.End)
	})
	f.finish = func(r outcome) { s.done = true; s.failure = r.failure }
	s.loop.dispatch(func() { drive(f) })
	return s
}

func NewSequence[T any](block func(context.Context, *SequenceScope[T])) iter.Seq[T] {
	return func(yield func(T) bool) {
		cursor := NewSequenceIterator(block)
		defer cursor.release()
		for cursor.HasNext() {
			if !yield(cursor.Next()) {
				return
			}
		}
	}
}

func (s *SequenceScope[T]) release() {
	s.delegate.close()
	s.delegate = sequenceReader[T]{}
	s.ready = false
	s.parked = nil
	s.done = true
}
func (s *SequenceScope[T]) Yield(ctx context.Context, value T) {
	if s.parked != nil || s.done {
		panic(NewIllegalStateException(Ptr("Generator already suspended"), nil))
	}
	s.parked = ctx.(*Frame).pause(false)
	s.ready = true
	s.value = value
}
func (s *SequenceScope[T]) YieldIterator(ctx context.Context, it Iterator[T]) {
	s.yieldReader(ctx, sequenceReader[T]{Iterator: it})
}
func (s *SequenceScope[T]) YieldSequence(ctx context.Context, xs *KSequence[T]) {
	s.yieldReader(ctx, xs.reader())
}
func (s *SequenceScope[T]) yieldReader(ctx context.Context, it sequenceReader[T]) {
	// Check inside the builder: its try/catch may handle the first
	// hasNext failure. A delegated value is pulled only from Next.
	if !it.hasElement() {
		return
	}
	s.delegate = it
	s.ready = true
	s.parked = ctx.(*Frame).pause(false)
}
func (s *SequenceScope[T]) YieldElements(ctx context.Context, xs any) {
	s.YieldIterator(ctx, IteratorOf[T](xs))
}
func (s *SequenceScope[T]) YieldAll(ctx context.Context, xs iter.Seq[T]) {
	it := SeqIterator(xs)
	s.yieldReader(ctx, sequenceReader[T]{it, it.Close})
}
func (s *SequenceScope[T]) HasNext() bool {
	for !s.ready && !s.done {
		if s.delegate.Iterator != nil {
			if s.delegate.HasNext() {
				s.ready = true
				break
			}
			s.delegate.close()
			s.delegate = sequenceReader[T]{}
		}
		if w := s.parked; w != nil {
			s.parked = nil
			w.resolve(nil, nil)
		}
		s.loop.runOne()
	}
	if s.failure != nil {
		r := s.failure
		s.failure = NewIllegalStateException(Ptr("Iterator has failed."), nil)
		panic(r)
	}
	return s.ready
}
func (s *SequenceScope[T]) Next() T {
	if !s.HasNext() {
		panic(NewNoSuchElementException(nil, nil))
	}
	if s.delegate.Iterator != nil {
		s.ready = false
		return s.delegate.Next()
	}
	value := s.value
	var zero T
	s.value, s.ready = zero, false
	return value
}

// Go iter.Seq adapters can originate in native dependencies. Stop a partially
// consumed iterator explicitly on terminal control flow, and as a fallback if
// a user retains only the public Iterator interface and later abandons it.
type PullIterator[T any] struct {
	next                 func() (T, bool)
	stop                 func()
	value                T
	ready, ended, failed bool
	cleanup              runtime.Cleanup
}

func SeqIterator[T any](seq iter.Seq[T]) *PullIterator[T] {
	next, stop := iter.Pull(seq)
	it := &PullIterator[T]{next: next, stop: stop}
	it.cleanup = runtime.AddCleanup(it, func(f func()) { f() }, stop)
	return it
}
func (it *PullIterator[T]) Close() {
	if it.ended {
		return
	}
	it.ended = true
	it.cleanup.Stop()
	it.stop()
}
func (it *PullIterator[T]) HasNext() bool {
	defer runtime.KeepAlive(it)
	if it.failed {
		panic(NewIllegalStateException(Ptr("Iterator has failed."), nil))
	}
	if !it.ready && !it.ended {
		// iter.Pull returns no further items after propagating a panic.
		// Kotlin preserves the failed state on both subsequent operations.
		it.failed = true
		it.value, it.ready = it.next()
		it.failed = false
		if !it.ready {
			it.Close()
		}
	}
	return it.ready
}
func (it *PullIterator[T]) Next() T {
	if !it.HasNext() {
		panic(NewNoSuchElementException(nil, nil))
	}
	it.ready = false
	return it.value
}
func EntriesIterator[K, V any](xs iter.Seq2[K, V]) *PullIterator[*Pair[K, V]] {
	return SeqIterator(Seq2ToPairs(xs))
}
