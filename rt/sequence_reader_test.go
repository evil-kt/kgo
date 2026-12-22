package rt

import (
	"context"
	"slices"
	"testing"
)

type countedIterator struct {
	pos    int
	size   int
	closed bool
}

func (c *countedIterator) HasNext() bool { return c.pos < c.size }
func (c *countedIterator) Next() int {
	if !c.HasNext() {
		panic(NewNoSuchElementException(nil, nil))
	}
	c.pos++
	return c.pos
}
func (c *countedIterator) Close() { c.closed = true }

func TestSequenceChecksDoNotAdvance(t *testing.T) {
	it := &countedIterator{size: 4}
	s := KSeqOnEach(KIteratorSequence[int](it), func(int) { t.Fatal("action before next") })
	if !KSeqAny(s) || it.pos != 0 || it.closed {
		t.Fatal("any consumed or closed its iterator", it)
	}
	if it.Next() != 1 {
		t.Fatal(it)
	}
	if _, ok := thrown(func() { KSeqAny(s) }).(IllegalStateException); !ok {
		t.Fatal("second iterator allowed")
	}

	events := []int{}
	base := KSequenceFromFactory(func() Iterator[int] { return it })
	m := KSeqMapIndexed(base, func(i, v int) int { events = append(events, i); return i + v })
	v := KSeqTake(KSeqDrop(m, 1), 1).Iterator()
	if !v.HasNext() || !v.HasNext() || it.pos != 2 || !slices.Equal(events, []int{0}) {
		t.Fatal(it, events)
	}
	if v.Next() != 4 || v.HasNext() || it.pos != 3 || !slices.Equal(events, []int{0, 1}) {
		t.Fatal(it, events)
	}
	if _, ok := thrown(func() { v.Next() }).(NoSuchElementException); !ok {
		t.Fatal("read past take limit")
	}
	v.(interface{ Close() }).Close()
	if it.closed || it.Next() != 4 {
		t.Fatal("the borrowed iterator should still be usable")
	}
}

func TestSequenceZipStopsBeforeReadingUnpairedValue(t *testing.T) {
	left := &countedIterator{size: 4}
	right := &countedIterator{size: 1}
	z := KSeqZipWith(KIteratorSequence[int](left), KIteratorSequence[int](right), func(x, y int) int { return x + y })
	if got := slices.Collect(z.All()); !slices.Equal(got, []int{2}) || left.pos != 1 || right.pos != 1 {
		t.Fatal(got, left, right)
	}
	if left.Next() != 2 || left.closed || right.closed {
		t.Fatal("zipped inputs were not preserved")
	}
}

func TestSequenceStopsOwnedPull(t *testing.T) {
	closed := 0
	native := ReferenceSequence[int](func(yield func(int) bool) {
		defer func() { closed++ }()
		yield(1)
	})
	first := KSeqMap(native, func(x int) int { t.Error("mapper should not run"); return x })
	if !KSeqAny(WidenKSequence[any](KSequenceOnce(first))) || closed != 1 {
		t.Fatal(closed)
	}
	probe := KSeqZip(first, EmptyKSequence[int]())
	if KSeqAny(probe) || closed != 2 {
		t.Fatal("native left not released", closed)
	}
	filtered := KSeqFilter(native, func(x int) bool { return x > 0 })
	if !KSeqAny(filtered) || closed != 3 {
		t.Fatal(closed)
	}
}

func TestSequenceYieldAllKeepsBorrowedIterator(t *testing.T) {
	inner := &countedIterator{size: 3}
	seq := NewKSequence(func(ctx context.Context, scope *SequenceScope[int]) {
		scope.YieldIterator(ctx, inner)
	})
	if !KSeqAny(seq) || inner.closed || inner.pos != 0 {
		t.Fatal(inner)
	}
	if got := slices.Collect(KSeqTake(seq, 1).All()); !slices.Equal(got, []int{1}) || inner.closed {
		t.Fatal(got, inner)
	}
	if inner.Next() != 2 {
		t.Fatal("discarded another element")
	}
}

func TestSequenceCompositionDelaysCallbacks(t *testing.T) {
	source := &countedIterator{size: 2}
	input := KIteratorSequence[int](source)
	fallback := 0
	s := KSeqIfEmpty(input, func() *KSequence[int] { fallback++; return EmptyKSequence[int]() })
	if !KSeqAny(s) || source.pos != 0 || fallback != 0 {
		t.Fatal(source, fallback)
	}
	other := &countedIterator{size: 3}
	more := KIteratorSequence[int](other)
	it := KSeqAppend(KSeqPlus(EmptyKSequence[int](), more), 9).Iterator()
	if !it.HasNext() || other.pos != 0 || it.Next() != 1 {
		t.Fatal(other)
	}
	if got := slices.Collect(KIteratorSequence(it).All()); !slices.Equal(got, []int{2, 3, 9}) {
		t.Fatal(got)
	}
}
