// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

import (
	"cmp"
	"slices"
	"unsafe"
)

// Resize is Kotlin's `copyOf(newSize)` of a primitive array: a new slice of n elements, the first min(len(a), n) copied, the rest the zero value.
func Resize[T any](a []T, n int) []T {
	out := make([]T, ArraySize(n))
	copy(out, a)
	return out
}

// SortedOrdered is `xs.sorted()` of a list or array of a Go ordered type: a new sorted slice, never nil (a nil slice is a `null`, ADR-0019; `slices.Sorted`
// gives nil for no elements).
func SortedOrdered[T cmp.Ordered](xs []T) []T {
	out := slices.Clone(xs)
	if out == nil {
		out = []T{}
	}
	slices.SortStableFunc(out, Compare[T])
	return out
}

// SortInPlace is `a.sort()` of an array of Double / Float or of a type whose order is Compare (a class with a CompareTo, NaN last): stable.
func SortInPlace[T any](a []T) {
	slices.SortStableFunc(a, Compare[T])
}

func checkCopyRange(src, dst, offset, start, end int) {
	if start < 0 || start > end || end > src || offset < 0 || end-start > dst-offset {
		panic(NewIndexOutOfBoundsException(Ptr("Invalid source or destination range"), nil))
	}
}

// CopyInto supports overlapping ranges in one backing array.
func CopyInto[T any](source, destination []T, destinationOffset, startIndex, endIndex int) []T {
	checkCopyRange(len(source), len(destination), destinationOffset, startIndex, endIndex)
	copy(destination[destinationOffset:], source[startIndex:endIndex])
	return destination
}

// CopyArrayInto preserves the identity and static type of the destination.
// A projected source may have narrower elements than the destination.
func CopyArrayInto[S, D any](source []S, destination []D, offset, start, end int) []D {
	if same, ok := any(source).([]D); ok {
		return CopyInto(same, destination, offset, start, end)
	}
	checkCopyRange(len(source), len(destination), offset, start, end)
	for i, v := range source[start:end] {
		destination[offset+i] = Widen[D](v)
	}
	return destination
}

// SortedDescendingOrdered is `xs.sortedDescending()` of a list of a Go ordered type: a new slice, the greatest first, never nil.
func SortedDescendingOrdered[T cmp.Ordered](xs []T) []T {
	out := SortedOrdered(xs)
	slices.Reverse(out)
	return out
}

// SortedDescending is `xs.sortedDescending()` of Doubles, Floats or a type whose order is Compare: a new, stably sorted slice, never nil (NaN first).
func SortedDescending[T any](xs []T) []T {
	out := slices.Clone(xs)
	if out == nil {
		out = []T{}
	}
	slices.SortStableFunc(out, func(a, b T) int { return Compare(b, a) })
	return out
}

// SortDescendingOrdered is `a.sortDescending()` of an array of a Go ordered type.
func SortDescendingOrdered[T cmp.Ordered](a []T) {
	slices.SortStableFunc(a, Compare[T])
	slices.Reverse(a)
}

// SortDescendingFunc is `a.sortDescending()` of an array of Doubles, Floats or a type whose order is Compare: stable, NaN first.
func SortDescendingFunc[T any](a []T) {
	slices.SortStableFunc(a, func(x, y T) int { return Compare(y, x) })
}

// SliceRange is `a.slice(from..last)` of an array: a new slice of the elements from `from` to `last` (both inclusive). An empty range
// (`from > last`) gives an empty slice whatever the bounds; a bound outside the array is a Go slice-bounds panic (Kotlin: an exception).
func SliceRange[T any](a []T, from, last int) []T {
	return SliceRangeUntil(a, from, last+1)
}

// SliceRangeUntil is `a.slice(from until to)` (`from..<to`): the elements from `from` (inclusive) to `to` (exclusive), see [SliceRange].
func SliceRangeUntil[T any](a []T, from, to int) []T {
	if from >= to {
		return OwnedArray([]T{})
	}
	return slices.Clone(a[from:to:len(a)])
}

// SameArray is `a === b` of two arrays (P-335, MK-09): the identity of the backing memory, the same first element and the same length. A view
// (`bytes.view(0, 2)`) of an array is not `===` to it unless it has the same length; two nil arrays (`null`) are the same. Two empty arrays made
// apart may compare equal, as Go gives them one address.
func SameArray[T any](a, b []T) bool {
	return len(a) == len(b) && unsafe.SliceData(a) == unsafe.SliceData(b)
}

func ArrayIterable[T any](a []T) Iterable[T]    { return SliceIterable[T](a) }
func ArrayReverse[T any](a []T, start, end int) { slices.Reverse(checkedSlice(a, start, end)) }
func checkedSlice[T any](a []T, start, end int) []T {
	if start > end {
		panic(NewIllegalArgumentException(Ptr("fromIndex exceeds toIndex"), nil))
	}
	if start < 0 || end > len(a) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return a[start:end]
}
func ReversedArray[T any](a []T) []T {
	out := append([]T{}, a...)
	slices.Reverse(out)
	return out
}
func ArrayPlus[T any](a []T, v T) []T { return append(append(make([]T, 0, len(a)+1), a...), v) }
func ConcatArrays[T any](a, b []T) []T {
	return append(append(make([]T, 0, len(a)+len(b)), a...), b...)
}

func ArraySort[T any](a []T, from, to int, descending bool) {
	sub := checkedSlice(a, from, to)
	if descending {
		SortDescendingFunc(sub)
	} else {
		SortInPlace(sub)
	}
}
func IsSorted[T any](xs []T, desc bool) bool {
	for i := 1; i < len(xs); i++ {
		c := Compare(xs[i-1], xs[i])
		if !desc && c > 0 || desc && c < 0 {
			return false
		}
	}
	return true
}
func PickIndices[T any](a []T, indices []int) []T {
	out := make([]T, len(indices))
	for i, n := range indices {
		out[i] = a[n]
	}
	return out
}

func SortArrayWith[T any](a []T, cmp Comparator[T], start, end int) {
	slices.SortStableFunc(checkedSlice(a, start, end), cmp.Compare)
}
func SortedArrayWith[T any](a []T, cmp Comparator[T]) []T {
	if len(a) == 0 {
		return a
	}
	data := slices.Clone(a)
	SortArrayWith(data, cmp, 0, len(data))
	return data
}

// BinarySearch returns the matching index or the bitwise inverse of the
// insertion index. Use the same ordering as a sorted Kotlin array.
func BinarySearch[T any](values []T, element T, from, to int) int {
	return BinarySearchWith(values, element, ComparatorFunc[T](Compare[T]), from, to)
}
func BinarySearchWith[T any](values []T, element T, comparator Comparator[T], from, to int) int {
	if from > to {
		panic(NewIllegalArgumentException(nil, nil))
	}
	if from < 0 || to > len(values) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	for from < to {
		mid := from + (to-from-1)/2
		n := comparator.Compare(values[mid], element)
		if n < 0 {
			from = mid + 1
		} else if n > 0 {
			to = mid
		} else {
			return mid
		}
	}
	return ^from
}
