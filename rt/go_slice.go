package rt

// A concrete kotlin.go.GoSlice<T> travels as []T. Only a Kotlin object
// boundary (List, Any, or a projected GoSlice) needs a tagged view. A nil
// header is still an object, distinct from a null *KList or a null *[]T.
type sliceStorage[T any] struct {
	values []T
	// Applied only to erased reads. A nested []U needs its own list view,
	// whereas Kotlin arrays with the same Go storage must stay arrays.
	box   func(T) any
	check func(T) T
}

// Array-returning intrinsics are boxed once by the compiler. Normalize
// only the nil header here: a Kotlin Array<T> result must be non-null.
func SliceArrayElements[T any](s []T) []T {
	if s == nil {
		return []T{}
	}
	return s
}

func NativeSliceView[T any](s []T) []T { return s }

// A reference array holds Kotlin array objects, not Go slice headers.
// Only the outer headers need to be built, and each row stays shared.
func GoSliceRows[T any](rows *KArray[*KArray[T]]) [][]T {
	if rows == nil {
		return nil
	}
	result := make([][]T, rows.Len())
	for i := range result {
		result[i] = rows.Get(i).Values()
	}
	return result
}

func GoSliceList[T any](s []T) *KList[T] {
	return GoSliceListBy(s, nil)
}
func GoSliceListBy[T any](s []T, box func(T) any) *KList[T] {
	return &KList[T]{backing: &sliceStorage[T]{values: s, box: box}}
}

// CheckedGoSliceList preserves a native slice's storage and checks each read,
// including iteration and erased List access. A Go int32 projection does not
// use the check for rune, despite both having the same underlying Go type.
func CheckedGoSliceList[T any](s []T, check func(T) T) *KList[T] {
	return &KList[T]{backing: &sliceStorage[T]{values: s, check: check}}
}
func NullableCheckedGoSliceList[T any](s *[]T, check func(T) T) *KList[T] {
	if s == nil {
		return nil
	}
	return CheckedGoSliceList(*s, check)
}
func NullableGoSliceList[T any](s *[]T, box func(T) any) *KList[T] {
	if s == nil {
		return nil
	}
	return GoSliceListBy(*s, box)
}

func (s *sliceStorage[T]) Len() int { return len(s.values) }
func (s *sliceStorage[T]) Get(i int) T {
	v := SliceGet(s.values, i)
	if s.check != nil {
		return s.check(v)
	}
	return v
}
func (s *sliceStorage[T]) Revision() uint64 { return 0 }
func (s *sliceStorage[T]) Set(int, T) T     { panic(NewUnsupportedOperationException(nil, nil)) }
func (s *sliceStorage[T]) Insert(int, T)    { panic(NewUnsupportedOperationException(nil, nil)) }
func (s *sliceStorage[T]) RemoveAt(int) T   { panic(NewUnsupportedOperationException(nil, nil)) }
func (s *sliceStorage[T]) readAny(i int) any {
	v := s.Get(i)
	if s.box != nil {
		return s.box(v)
	}
	return Erase(v)
}

func SliceGet[T any](s []T, i int) T {
	checkListIndex(i, len(s), false)
	return s[i]
}
func SliceSet[T any](s []T, i int, x T) {
	checkListIndex(i, len(s), false)
	s[i] = x
}
func SliceWindow[T any](s []T, low, high int) []T {
	checkListRange(low, high, cap(s))
	return s[low:high]
}
func GoSliceWithCapacity[T any](capacity int) []T {
	if capacity < 0 {
		panic(NewIllegalArgumentException(Ptr("Negative capacity"), nil))
	}
	return make([]T, 0, capacity)
}
func CopyGoSlice[T any](xs *KList[T]) []T {
	result := make([]T, xs.Len())
	for i := range result {
		result[i] = xs.Get(i)
	}
	return result
}

// Remember the actual header across covariant views and erased casts.
// A subList has a different identity and is not itself a GoSlice.
type sliceHeader interface {
	nativeSlice() any
	nilSlice() bool
	sliceCapacity() int
	window(int, int) any
}

func (s *sliceStorage[T]) nativeSlice() any   { return s.values }
func (s *sliceStorage[T]) nilSlice() bool     { return s.values == nil }
func (s *sliceStorage[T]) sliceCapacity() int { return cap(s.values) }
func (s *sliceStorage[T]) window(low, high int) any {
	view := *s
	view.values = SliceWindow(s.values, low, high)
	return &KList[T]{backing: &view}
}
func (l *KList[T]) sliceHeader() sliceHeader {
	if s, ok := l.backing.(*sliceStorage[T]); ok {
		return s
	}
	return nil
}
func headerOf(v any) sliceHeader {
	if l, ok := originalIdentity(v).(interface{ sliceHeader() sliceHeader }); ok {
		return l.sliceHeader()
	}
	return nil
}
func GoSliceCapacity(v any) int { return headerOf(v).sliceCapacity() }
func GoSliceIsNil(v any) bool   { return headerOf(v).nilSlice() }
func ProjectedSliceWindow[T any](v any, low, high int) *KList[T] {
	return CastKList[T](headerOf(v).window(low, high), "GoSlice", false, false)
}

// Go parameters of type any receive the original native slice. Ordinary
// Kotlin arrays and lists keep their established representations.
func NativeSliceArgument(v any) any {
	if s := headerOf(v); s != nil {
		return s.nativeSlice()
	}
	return v
}
func CastGoSliceOrNil[T any](v any, safe bool) *[]T {
	if s := headerOf(v); s != nil {
		if raw, ok := s.nativeSlice().([]T); ok {
			return &raw
		}
	}
	if !safe && !isNilValue(v) {
		castFail(v, "kotlin.go.GoSlice")
	}
	return nil
}
func CastGoSlice[T any](v any) []T {
	if s := CastGoSliceOrNil[T](v, false); s != nil {
		return *s
	}
	castFail(nil, "kotlin.go.GoSlice")
	return nil
}
