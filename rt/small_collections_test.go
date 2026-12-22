package rt

import (
	"sync"
	"testing"
)

func TestSharedCollectionIdentity(t *testing.T) {
	first := SharedEmptyList[string]()
	numbers := SharedEmptySet[int]()
	table := SharedEmptyMap[int, string]()
	if !SameReference(first, SharedEmptyList[int]()) ||
		!SameReference(numbers, SharedEmptySet[string]()) ||
		!SameReference(table, SharedEmptyMap[any, any]()) {
		t.Fatal("empty identity changed with static element type")
	}
	if SameReference(first, numbers) || SameReference(table, first) || SameReference(numbers, table) {
		t.Fatal("empty identities crossed collection classifiers")
	}
	if IsCollectionType(first, "MutableList", false) || IsCollectionType(numbers, "MutableSet", false) ||
		IsCollectionType(table, "MutableMap", false) {
		t.Fatal("read-only empty classifiers reported mutable")
	}
	if !IsCollectionType(first, "List", false) || !IsCollectionType(numbers, "Set", false) ||
		!IsCollectionType(table, "Map", false) {
		t.Fatal("read-only empty collection type lost")
	}
	var group sync.WaitGroup
	for range 40 {
		group.Go(func() {
			if first != SharedEmptyList[string]() || numbers != SharedEmptySet[int]() || table != SharedEmptyMap[int, string]() {
				t.Error("unstable typed handles")
			}
		})
	}
	group.Wait()
}

func TestHashOverridesAndLiveEntryView(t *testing.T) {
	m := NewKotlinHashMap[string, *int](true, 0, 1)
	invoked := 0
	BindHashMap(m, MapMethods[string, *int]{
		Put: EraseMapWrite(func(k string, v *int) *int {
			invoked++
			if v == nil {
				return HashPut[*int](m, k, v, true)
			}
			return HashPut[*int](m, k, Ptr(*v+1), true)
		}),
	})
	if got := HashPutOpt(m, "k", Ptr(1), false); !got.IsNull() {
		t.Fatal("unexpected initial value", got)
	}
	entry := ReadMapEntries(m).Iterator().Next()
	erased := CastReadEntry[any, any](entry, false, false)
	if erased.Current() != 2 {
		t.Fatal("projected value")
	}
	old := HashPutOpt(m, "k", Ptr(-1), false)
	if old.IsNull() || *old.Get() != 2 || erased.Current() != 0 {
		t.Fatal("zero and old value")
	}
	old = HashPutOpt(m, "k", nil, false)
	if old.IsNull() || *old.Get() != 0 || erased.Current() != nil || invoked != 3 {
		t.Fatal("null and previous value", invoked)
	}
	if IsDetachedEntry(erased) || !SameReference(erased, entry) {
		t.Fatal("live entry identity")
	}
	snapshot := ReadEntryOf(entry.CurrentKey(), entry.Current())
	if !IsDetachedEntry(snapshot) || !IsDetachedEntry(CastReadEntry[any, any](snapshot, false, false)) {
		t.Fatal("lost detached entry flag")
	}
}

func TestErasedListEditsAndIteratorVersion(t *testing.T) {
	original := OwnedArrayList([]*int{Ptr(1), nil, Ptr(4)})
	cast := CastKList[any](original, "MutableList", false, false)
	if !SameReference(original, cast) || cast.Get(0) != 1 || cast.Get(1) != nil {
		t.Fatal("erased view")
	}
	if v := cast.Set(1, 7); v != nil || *original.Get(1) != 7 {
		t.Fatal("write-through")
	}
	previous := original.Revision()
	cast.Insert(2, 9)
	if original.Revision() == previous || cast.Revision() != original.Revision() {
		t.Fatal("iterator revision")
	}
	if item := cast.RemoveAt(2); item != 9 || original.Len() != 3 {
		t.Fatal("remove")
	}
}
