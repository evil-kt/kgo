package rt

import (
	"slices"
	"testing"
)

func TestDequeProjectionRetainsRing(t *testing.T) {
	q := DequeFrom([]int{1, 2, 3, 4})
	q.Edge(false, true)
	q.AddLast(5)
	class := ClassToken[*Deque[any]]("kotlin.collections.ArrayDeque")
	view := CastToken[*Deque[any]](class, q)
	list := CastKList[any](view, "List", false, false)
	if !SameReference(q, view) || !SameReference(q, list) || list.Get(0) != 2 || view.Edge(true, false) != 5 {
		t.Fatal("detached deque")
	}
	it := view.Iterator()
	q.Set(0, 42)
	if it.Next() != 42 {
		t.Fatal("replacement not visible")
	}
	q.AddLast(6)
	if failure := thrown(func() { it.Next() }); failure == nil || failure.Kind() != "ConcurrentModificationException" {
		t.Fatal("iterator ignored original revision")
	}
	view.Edge(false, true)
	view.Edge(true, true)
	view.AddFirst(2)
	view.AddLast(6)
	view.InsertAll(1, []any{11, 12})
	if !slices.Equal(q.Values(), []int{2, 11, 12, 3, 4, 5, 6}) {
		t.Fatal(q)
	}
	view.RemoveRange(1, 3)
	if !view.Filter([]any{3, 5}, false) || !slices.Equal(q.Values(), []int{2, 4, 6}) {
		t.Fatal(q)
	}
	if view.RemoveAt(1) != 4 || view.Set(0, 9) != 2 || view.IndexOf(6, true) != 1 {
		t.Fatal(view)
	}
	if back := Widen[*Deque[int]](view); back != q {
		t.Fatal("nested cast lost the original ring")
	}
	view.Clear()
	if q.Len() != 0 || list.Len() != 0 {
		t.Fatal(list)
	}
}
