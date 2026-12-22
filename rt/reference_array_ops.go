package rt

import (
	"slices"
	"sort"
)

// A cast is based on the component of the original array, including when
// empty. A read-only projection never changes the runtime component.
func IsReferenceArray[T any](value any, nullable bool, kinds ...ComponentKind) bool {
	if isNilValue(value) {
		return nullable
	}
	a, ok := value.(arrayStorage)
	if !ok {
		return false
	}
	return componentFor[T](kinds).accepts(a.arrayType())
}
func CastReferenceArray[T any](value any, nullable, safe bool, kinds ...ComponentKind) *KArray[T] {
	if isNilValue(value) {
		if nullable || safe {
			return nil
		}
		castFail(nil, "kotlin.Array")
	}
	if !IsReferenceArray[T](value, false, kinds...) {
		if safe {
			return nil
		}
		castFail(value, "kotlin.Array")
	}
	return referenceView[T](originalIdentity(value).(arrayStorage))
}
func (*KArray[T]) projectElements(value any) (any, bool) {
	a, ok := value.(arrayStorage)
	if !ok || !componentFor[T](nil).accepts(a.arrayType()) {
		return nil, false
	}
	return referenceView[T](originalIdentity(a).(arrayStorage)), true
}
func referenceView[T any](origin arrayStorage) *KArray[T] {
	if same, ok := origin.(*KArray[T]); ok {
		return same
	}
	return &KArray[T]{source: origin}
}

// All bounds are checked before the first mutation. A projected view
// delegates permutations to the physical array, including null slots.
func (a *KArray[T]) bounds(bounds []int) (int, int) {
	n := a.Len()
	if len(bounds) == 0 {
		return 0, n
	}
	if len(bounds) != 2 || bounds[0] > bounds[1] {
		panic(NewIllegalArgumentException(Ptr("fromIndex exceeds toIndex"), nil))
	}
	if bounds[0] < 0 || bounds[1] > n {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return bounds[0], bounds[1]
}
func (a *KArray[T]) arrayClone(from, to int) arrayStorage {
	if a.source != nil {
		return a.source.arrayClone(from, to)
	}
	clone := ReferenceArray(slices.Clone(a.data[from:to]), a.kind)
	for index := range a.nulls {
		if index >= from && index < to {
			if clone.nulls == nil {
				clone.nulls = make(map[int]struct{})
			}
			clone.nulls[index-from] = struct{}{}
		}
	}
	return clone
}
func (a *KArray[T]) Copy(bounds ...int) *KArray[T] {
	if len(bounds) == 2 && bounds[1] > a.Len() {
		panic(NewIndexOutOfBoundsException(Ptr("toIndex exceeds array size"), nil))
	}
	start, end := a.bounds(bounds)
	return referenceView[T](a.arrayClone(start, end))
}
func (a *KArray[T]) arraySwap(i, j int) {
	if a.source != nil {
		a.source.arraySwap(i, j)
		return
	}
	a.data[i], a.data[j] = a.data[j], a.data[i]
	if len(a.nulls) == 0 {
		return
	}
	_, x := a.nulls[i]
	_, y := a.nulls[j]
	if x != y {
		if y {
			i, j = j, i
		}
		delete(a.nulls, i)
		a.nulls[j] = struct{}{}
	}
}
func (a *KArray[T]) Reverse(bounds ...int) {
	start, end := a.bounds(bounds)
	if a.source == nil && len(a.nulls) == 0 {
		slices.Reverse(a.data[start:end])
		return
	}
	for i, j := start, end-1; i < j; i, j = i+1, j-1 {
		a.arraySwap(i, j)
	}
}
func (a *KArray[T]) Reversed() *KArray[T] {
	if a.Len() == 0 {
		return a
	}
	out := a.Copy()
	out.Reverse()
	return out
}
func (a *KArray[T]) Shuffle(random RandomSource) {
	for i := a.Len() - 1; i > 0; i-- {
		a.arraySwap(i, random.IntRange(0, i+1))
	}
}

type arrayOrdering[T any] struct {
	array      *KArray[T]
	first, len int
	cmp        func(T, T) int
}

func (s *arrayOrdering[T]) Len() int { return s.len }
func (s *arrayOrdering[T]) Less(i, j int) bool {
	return s.cmp(s.array.Get(s.first+i), s.array.Get(s.first+j)) < 0
}
func (s *arrayOrdering[T]) Swap(i, j int) { s.array.arraySwap(s.first+i, s.first+j) }
func (a *KArray[T]) sort(cmp func(T, T) int, bounds []int) {
	start, end := a.bounds(bounds)
	if a.source == nil && len(a.nulls) == 0 {
		slices.SortStableFunc(a.data[start:end], cmp)
	} else {
		sort.Stable(&arrayOrdering[T]{a, start, end - start, cmp})
	}
}
func (a *KArray[T]) Sort(descending bool, bounds ...int) {
	cmp := Compare[T]
	if descending {
		cmp = func(a, b T) int { return Compare(b, a) }
	}
	a.sort(cmp, bounds)
}
func (a *KArray[T]) Sorted(descending bool) *KArray[T] {
	if a.Len() == 0 {
		return a
	}
	out := a.Copy()
	out.Sort(descending)
	return out
}
func SortReferenceArrayWith[T, C any](a *KArray[T], cmp Comparator[C], bounds ...int) {
	ProjectArray[C](a).sort(cmp.Compare, bounds)
}
func SortedReferenceArrayWith[T, C any](a *KArray[T], cmp Comparator[C]) *KArray[T] {
	if a.Len() == 0 {
		return a
	}
	out := a.Copy()
	SortReferenceArrayWith(out, cmp)
	return out
}
