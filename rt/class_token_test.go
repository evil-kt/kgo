package rt

import (
	"slices"
	"testing"
)

func TestArrayClassIsOriginalComponent(t *testing.T) {
	number := ArrayClassToken[any](NumberComponent)
	text := ArrayClassToken[any](CharSequenceComponent)
	erased := ArrayClassToken[any]()
	if number.Equals(erased) || text.Equals(erased) || text.Equals(number) {
		t.Fatal("erased classifiers should retain their components")
	}
	if !ArrayClassToken[int]().Equals(ArrayClassToken[*int]()) {
		t.Fatal("nullable scalar boxes leaked into array classifier")
	}
	if number.IsInstance(ReferenceArray([]any{1})) || number.IsInstance(ReferenceArray([]any{})) {
		t.Fatal("array contents cannot make an Any array into a Number array")
	}
	words := ReferenceArray([]string{"one", "two"})
	projected := CastToken[*KArray[any]](text, words)
	if !SameReference(projected, words) || !DynamicClass(projected).Equals(ArrayClassToken[string]()) {
		t.Fatal("cast lost identity or component")
	}
	projected.Set(0, "first")
	if words.Get(0) != "first" || SafeTokenRef[*KArray[any]](number, words) != nil {
		t.Fatal("incorrect write-through or safeCast")
	}
	numbers := ReferenceArray([]any{1, nil}, NumberComponent)
	copy := numbers.Copy()
	if !number.IsInstance(copy) || SameReference(copy, numbers) {
		t.Fatal("copy did not preserve array class")
	}
	if thrown(func() { copy.Set(1, "string") }) == nil || !copy.arrayNull(1) {
		t.Fatal("illegal store into Number array")
	}
	if thrown(func() { copy.Set(0, numbers) }) == nil || copy.Get(0) != 1 {
		t.Fatal("nested array accepted in a scalar slot")
	}
	before := ReferenceArray([]any{9, "bad"})
	if thrown(func() { CopyReferenceArray(before, copy, 0, 0, 2) }) == nil || copy.Get(0) != 9 || !copy.arrayNull(1) {
		t.Fatal("copy bypassed component check")
	}
	outer := ReferenceArray([]*KArray[any]{numbers}, NumberComponent)
	if DynamicClass(outer).Equals(ArrayClassToken[*KArray[any]]()) || thrown(func() { outer.Set(0, before) }) == nil {
		t.Fatal("nested component lost")
	}
}

func TestErasedIterationIsLazyAndSharesPosition(t *testing.T) {
	opens := 0
	source := KSequenceFromFactory(func() Iterator[int] {
		opens++
		return ArrayIterator([]int{1, 2, 3})
	})
	once := KSequenceOnce(source)
	sequence := ClassToken[*KSequence[any]]("kotlin.sequences.Sequence")
	if IsIterationType(source, "Iterable", false) || IsIterationType(ReferenceArray([]int{1}), "Iterable", false) ||
		IsIterationType(KotlinMapOf[int, string](), "Iterable", false) {
		t.Fatal("an iterator() method alone is not Iterable")
	}
	cast := CastToken[*KSequence[any]](sequence, once)
	if !SameReference(cast, once) || opens != 0 {
		t.Fatal("type test opened a one-shot source")
	}
	it := cast.Iterator()
	if opens != 1 || it.Next() != 1 || thrown(func() { once.Iterator() }) == nil {
		t.Fatal("lost single-use state")
	}
	list := ListOf(1, 2, 3)
	cursor := ListIteratorAt[int](list, 0)
	raw := CastIterator[any](cursor, "Iterator", false, false)
	other := CastCursor[any](raw, "ListIterator", false, false)
	if cursor.Next() != 1 || raw.Next() != 2 || other.Previous() != 2 || !SameReference(other, cursor) {
		t.Fatal("cursor state detached")
	}
	other.Remove()
	if !slices.Equal(list.Values(), []int{1, 3}) || cursor.Next() != 3 {
		t.Fatal(list.Values())
	}
}
