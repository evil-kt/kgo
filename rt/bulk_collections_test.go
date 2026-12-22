package rt

import (
	"slices"
	"testing"
)

func TestDequeRemoveRangeAcrossWrap(t *testing.T) {
	for capacity := 0; capacity <= 12; capacity++ {
		for head := 0; head < max(1, capacity); head++ {
			for size := 0; size <= capacity; size++ {
				before := make([]int, size)
				for i := range before {
					before[i] = i + 1
				}
				for from := 0; from <= size; from++ {
					for to := from; to <= size; to++ {
						d := NewDeque[int](capacity)
						d.head, d.size = head, size
						for i, x := range before {
							d.values[d.pos(i)] = x
						}
						saved := d.SubList(0, size)
						part := saved.AsReversed().SubList(size-to, size-from)
						part.Clear()
						expected := slices.Delete(slices.Clone(before), from, to)
						if !slices.Equal(d.Values(), expected) || !slices.Equal(saved.Values(), expected) || part.Len() != 0 {
							t.Fatalf("cap=%d head=%d %v delete [%d,%d) got %v view %v", capacity, head, before, from, to, d.Values(), saved.Values())
						}
						for i := d.size; i < capacity; i++ {
							if d.values[d.pos(i)] != 0 {
								t.Fatalf("retained slot in %v", d.values)
							}
						}
						if (from == to) != (d.Revision() == 0) {
							t.Fatal("wrong revision")
						}
					}
				}
			}
		}
	}
}

func TestBulkPreservesIdentitiesAndAliases(t *testing.T) {
	a, b := []int{1}, []int{1}
	xs := ListOf(a, b)
	if !CollectionRemoveAll(xs, ListOf(b), false) || xs.Len() != 1 || !SameReference(xs.Get(0), a) {
		t.Fatal("arrays must compare by identity")
	}
	ints := ListOf(0, 1, 2, 3, 4, 5, 6)
	if !CollectionRemoveAll(ints, ints.SubList(1, 5), false) || !slices.Equal(ints.Values(), []int{0, 5, 6}) {
		t.Fatal(ints)
	}
	var wide MutableCollection[any] = ListOf[any]()
	if !CollectionAddAll(wide, ints, false) || !CollectionContainsAll(wide, ints, false) {
		t.Fatal(wide)
	}
	target := []*int{nil, nil, nil, Ptr(-1), Ptr(-1)}
	got := CollectionArrayInto(ints, target)
	if !SameReference(got, target) || *got[2] != 6 || got[3] != nil || *got[4] != -1 {
		t.Fatal(got)
	}
	short := make([]any, 1)
	if got := CollectionArrayInto(ints, short); len(got) != 3 || got[1] != 5 || short[0] != nil {
		t.Fatal(got)
	}
}

func TestRequirePresentViews(t *testing.T) {
	source := ListOf(Ptr(1), Ptr(2))
	view := RequireList[int](source)
	read := RequireIterable[int](source)
	source.Set(0, Ptr(3))
	if view.Get(0) != 3 || read.Iterator().Next() != 3 || !SameReference(source, view) || !SameReference(source, read) {
		t.Fatal("lost view")
	}
	source.Add(nil)
	if thrown(func() { RequireList[int](source) }) == nil {
		t.Fatal("null was accepted")
	}
	if thrown(func() { view.Get(2) }) == nil {
		t.Fatal("later null unboxed")
	}
	a := []*struct{ N int }{{1}, {2}}
	if !SameReference(RequireArray[*struct{ N int }](a), a) {
		t.Fatal("copied a reference array")
	}
}
