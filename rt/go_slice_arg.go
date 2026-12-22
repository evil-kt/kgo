package rt

import "unsafe"

// SliceValue is used only to instantiate a Kotlin generic when the caller
// knows the argument is a GoSlice. The Go ABI of the slice is unchanged.
// The compiler does not tag ordinary arrays, even if they also use []T.
type SliceValue[T any] []T

type sliceArgument interface{ kotlinSlice() any }

func (s SliceValue[T]) projectedSource() any { return GoSliceList([]T(s)) }
func (s SliceValue[T]) kotlinSlice() any     { return s.projectedSource() }

// TagSliceRows adapts GoSlice<GoSlice<T>> to a generic GoSlice<E>.
// Converting the pointer to a row without unsafe.Pointer is intentional:
// Go itself requires identical underlying types ([]T and SliceValue[T]).
// Reconstruct the outer slice over those same headers, retaining len,
// capacity and nil. Go writes of whole rows must stay visible either way.
func TagSliceRows[T any](rows [][]T) []SliceValue[T] {
	first := (*SliceValue[T])(unsafe.SliceData(rows))
	return unsafe.Slice(first, cap(rows))[:len(rows)]
}

// A read-only List needs no writable storage conversion or row scan.
func TagSliceList[T any](rows *KList[[]T]) *KList[SliceValue[T]] {
	return WidenKListBy(rows, func(row []T) SliceValue[T] { return row })
}
