package rt

import (
	"slices"
	"testing"
)

func TestReferenceArrayViews(t *testing.T) {
	values := []int{1, 2, 3, 99}
	a := ReferenceArray(values)
	wide := ProjectArray[any](a)
	view := ReferenceArrayListView[int](a, false)
	nullable := WidenKList[*int](view)
	target := CollectionReferenceArrayInto(ListOf(7, 8), a)
	if !SameReference(a, target) || !SameReference(a, wide) {
		t.Fatal("array identity")
	}
	if !slices.Equal(values, []int{7, 8, 0, 99}) || wide.Get(2) != nil || nullable.Get(2) != nil {
		t.Fatal("sentinel", values, wide.Values())
	}
	if !ReferenceArrayEqual(a, ReferenceArray([]any{7, 8, nil, 99})) {
		t.Fatal("logical elements")
	}
	CopyReferenceArray(a, a, 1, 0, 3)
	if got := ReferenceArrayText(wide); got != "[7, 7, 8, null]" {
		t.Fatal(got)
	}
	a.Set(3, 0)
	if wide.Get(3) != 0 || nullable.Get(3) == nil {
		t.Fatal("zero after null")
	}
	values[0] = 42
	if wide.Get(0) != 42 || view.Get(0) != 42 {
		t.Fatal("native slice update lost")
	}
	wide.Set(1, 55)
	if values[1] != 55 {
		t.Fatal("projected write lost")
	}
}
