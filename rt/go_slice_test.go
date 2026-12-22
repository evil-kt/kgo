package rt

import (
	"strings"
	"testing"
)

func TestGoSliceListContract(t *testing.T) {
	nilList, empty := GoSliceList[int](nil), GoSliceList([]int{})
	if !GoSliceIsNil(nilList) || GoSliceIsNil(empty) || nilList.Len() != 0 ||
		!nilList.Equals(empty) || !empty.Equals(SharedEmptyList[int]()) || nilList.HashCode() != empty.HashCode() {
		t.Fatal("nil and empty slices differ only at the Go boundary")
	}
	if CastGoSlice[int](nilList) != nil || CastGoSliceOrNil[int](nilList, true) == nil ||
		NullableGoSliceList[int](nil, nil) != nil || CastGoSliceOrNil[int](nil, true) != nil {
		t.Fatal("nil header confused with null")
	}
	if got := NativeSliceArgument(nilList); got == nil || got.([]int) != nil {
		t.Fatal("lost dynamic slice type")
	}
	if xs := ReferenceArray(SliceArrayElements([]int(nil))); xs == nil || xs.Len() != 0 {
		t.Fatal("nil Go slice did not become an empty, non-null Array")
	}
	raw := make([]string, 2, 4)
	raw[0], raw[1] = "a", "b"
	xs := GoSliceList(raw)
	widened := WidenKList[any](xs)
	erased := CastKList[any](xs, "GoSlice", false, false)
	iterable := WidenIterable[any, string](xs)
	for _, x := range []any{xs, widened, erased, iterable} {
		for _, k := range []string{"List", "Collection", "Iterable", "GoSlice", "RandomAccess"} {
			if !IsCollectionType(x, k, false) {
				t.Errorf("%T lost %s", x, k)
			}
		}
		for _, k := range []string{"MutableList", "MutableIterable", "MutableCollection", "ArrayList"} {
			if IsCollectionType(x, k, false) {
				t.Errorf("%T spuriously implements %s", x, k)
			}
		}
		if CastKList[any](x, "MutableList", false, true) != nil || !SameReference(xs, x) {
			t.Fatal("cast or identity")
		}
		header := CastGoSlice[string](x)
		if cap(header) != 4 || len(header) != 2 || &header[0] != &raw[0] {
			t.Fatal("cast copied the slice")
		}
	}
	for _, v := range []any{raw, ReferenceArray(raw), ListFrom(raw), xs.SubList(0, 1), xs.AsReversed(), nil} {
		if IsCollectionType(v, "GoSlice", false) || CastKList[any](v, "GoSlice", false, true) != nil {
			t.Errorf("%T is not a GoSlice", v)
		}
	}
	if !SameReference(GoSliceList(raw), widened) || SameReference(GoSliceList(raw[:1]), widened) ||
		SameReference(GoSliceList(raw[:len(raw):len(raw)]), widened) {
		t.Fatal("header identity dropped capacity or length")
	}
	raw[0] = "changed"
	if erased.Get(0) != "changed" || widened.Get(0) != "changed" || GoSliceCapacity(erased) != 4 ||
		ProjectedSliceWindow[any](widened, 0, 3).Len() != 3 || CastGoSliceOrNil[int](xs, true) != nil {
		t.Fatal("erased view detached from Go storage")
	}
	if CastKList[any](xs.SubList(0, 2), "MutableList", false, true) != nil ||
		IsIterationType(xs.Iterator(), "MutableIterator", false) ||
		IsIterationType(ListIteratorAt[string](xs, 0), "MutableListIterator", false) {
		t.Fatal("read-only iterator or subList exposed as mutable")
	}
	if mustPanic(func() { xs.Set(0, "bad") }) == "" || mustPanic(func() { erased.Add("bad") }) == "" ||
		mustPanic(func() { xs.RemoveAt(0) }) == "" {
		t.Fatal("mutable operation unexpectedly succeeded")
	}
	if ex := mustPanic(func() { CastKList[any](xs, "MutableList", false, false) }); !strings.Contains(ex, "ClassCastException") {
		t.Fatalf("unexpected runtime cast: %s", ex)
	}
}

func TestGoSliceNestedViews(t *testing.T) {
	raw := [][]string{{"a", "b"}, nil}
	calls := 0
	source := GoSliceListBy(raw, func(x []string) any { calls++; return GoSliceList(x) })
	rows := WidenKListBy(source, GoSliceList[string])
	erased := CastKList[any](rows, "GoSlice", false, false)
	if calls != 0 {
		t.Fatal("eager conversion of rows")
	}
	if !GoSliceIsNil(erased.Get(1)) || calls != 1 {
		t.Fatal("nested nil")
	}
	saved := rows.Get(0)
	raw[0][0] = "K"
	if saved.Get(0) != "K" {
		t.Fatal("lost row alias")
	}
	raw[0] = []string{"z"}
	if saved.Get(0) != "K" || rows.Get(0).Get(0) != "z" {
		t.Fatal("row header semantics")
	}
	if source.IndexOf([]string{"z"}) != 0 || source.LastIndexOf([]string{}) != 1 ||
		!source.SubList(0, 1).Contains([]string{"z"}) {
		t.Fatal("nested equality")
	}
	want := ListOf(ListOf("z"), ListOf[string]())
	if !source.Equals(want) || !want.Equals(source) || !rows.Equals(source) || source.String() != "[[z], []]" || source.HashCode() != want.HashCode() {
		t.Fatalf("wanted %v, got %v / %v", want, source, rows)
	}
	k := ErasedClass("kotlin.go.GoSlice")
	if !k.IsInstance(rows) || k.IsInstance(want) || !k.Equals(DynamicClass(erased)) {
		t.Fatal("KClass")
	}
	if xs := CastGoSlice[[]string](erased); &xs[0] != &raw[0] {
		t.Fatal("lost outer array")
	}
}

func TestGoSliceWindowAndCopy(t *testing.T) {
	empty := GoSliceWithCapacity[int](3)
	a := append(empty, 1)
	b := append(a, 2)
	if len(a) != 1 || SliceGet(SliceWindow(a, 0, 2), 1) != 2 {
		t.Fatal("reslice")
	}
	copied := CopyGoSlice(GoSliceList(b))
	SliceSet(b, 0, 4)
	if a[0] != 4 || copied[0] != 1 {
		t.Fatal("header copy or detached snapshot")
	}
	for _, bad := range []func(){func() { SliceGet(b, -1) }, func() { SliceSet(b, len(b), 0) }, func() { SliceWindow(a, 0, 4) }} {
		if ex := mustPanic(bad); !strings.Contains(ex, "IndexOutOfBoundsException") {
			t.Fatalf("wrong bounds exception %s", ex)
		}
	}
}

func TestGoSliceGenericSlots(t *testing.T) {
	raw := make([][]int, 2, 4)
	raw[0] = []int{1}
	tagged := TagSliceRows(raw)
	if TagSliceRows[int](nil) != nil || TagSliceRows([][]int{}) == nil || len(tagged) != len(raw) || cap(tagged) != cap(raw) {
		t.Fatal("a generic argument changed the header")
	}
	nilRow := tagged[1]
	if IsNil(nilRow) || !GoSliceIsNil(Erase(nilRow)) || !IsCollectionType(nilRow, "GoSlice", false) ||
		IsCollectionType([]int{1}, "GoSlice", false) || IsCollectionType(Erase([]int{1}), "List", false) {
		t.Fatal("generic array vs slice")
	}
	tagged[0][0] = 4
	tagged[1] = []int{9}
	if raw[0][0] != 4 || raw[1][0] != 9 {
		t.Fatal("row or element copied")
	}
	tagged = append(tagged, []int{10})
	if len(raw) != 2 || raw[:3][2][0] != 10 {
		t.Fatal("append did not share capacity")
	}
	views := TagSliceList(GoSliceList(raw))
	raw[1] = []int{5}
	if views.Get(1)[0] != 5 || !IsCollectionType(Erase(views.Get(1)), "GoSlice", false) {
		t.Fatal("list did not stay live")
	}
}
