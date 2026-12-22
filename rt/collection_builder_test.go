package rt

import "testing"

func expectFrozen(t *testing.T, f func()) {
	t.Helper()
	defer func() {
		if _, ok := recover().(UnsupportedOperationException); !ok {
			t.Error("expected read-only operation to fail")
		}
	}()
	f()
}

func TestBuilderViewsRespectFinish(t *testing.T) {
	input := StartBuilding(ListOf(1, 2))
	view := input.SubList(0, 1)
	reverse := view.AsReversed()
	cur := ListCursor[int](reverse, 0)
	if cur.Next() != 1 {
		t.Fatal("first element")
	}
	view.Set(0, 3)
	out := FinishBuilding(input)
	expectFrozen(t, func() { cur.Remove() })
	expectFrozen(t, func() { reverse.Insert(0, 0) })
	expectFrozen(t, func() { CollectionRemoveAll[int, int](view, ListOf[int](), false) })
	expectFrozen(t, func() { input.Clear() })
	if out.Get(0) != 3 || out.Len() != 2 {
		t.Fatal("mutated after finish")
	}
	m := StartBuilding(KotlinMapOf[string, int]())
	m.Put("a", 4)
	keys := MapKeysView(m)
	values := MapValuesView(m)
	e := MutableEntries(m).Iterator().Next()
	m.Put("a", 5)
	if e.Current() != 5 {
		t.Fatal("nonstructural write invalidated entry")
	}
	m.Put("b", 9)
	func() {
		defer func() {
			if _, ok := recover().(ConcurrentModificationException); !ok {
				t.Fatal("stale key view worked")
			}
		}()
		_ = e.CurrentKey()
	}()
	fresh := MutableEntries(m).Iterator().Next()
	FinishBuilding(m)
	expectFrozen(t, func() { keys.Remove("missing") })
	expectFrozen(t, func() { values.Remove(99) })
	expectFrozen(t, func() { fresh.SetValue(7) })
	expectFrozen(t, func() { MapPutAll(m, KotlinMapOf[string, int](), false) })
	if m.GetValue("a") != 5 {
		t.Fatal("map mutated after finish")
	}
}
func TestNullableMapWriteKeepsAliases(t *testing.T) {
	a := KotlinMapOf[string, int]()
	a.Put("fixed", 123)
	b := ProjectMap[*string, *int](a, false, false)
	c := ProjectMap[any, any](a, false, false)
	b.Put(Ptr("fixed"), nil)
	b.Put(nil, Ptr(8))
	if !SameReference(a, b) || !SameReference(c, b) || a.Len() != 2 || b.Len() != 2 {
		t.Fatal("changed map identity")
	}
	if v, ok := c.Get("fixed"); !ok || v != nil {
		t.Fatalf("present null %v %v", v, ok)
	}
	if v, ok := c.Get(nil); !ok || v != 8 {
		t.Fatalf("null key %v %v", v, ok)
	}
	if !b.Remove(nil) || a.Len() != 1 {
		t.Fatal("remove did not write through")
	}
	a.Put("x", 7)
	if p := b.GetValue(Ptr("x")); p == nil || *p != 7 {
		t.Fatal("typed write")
	}
}
