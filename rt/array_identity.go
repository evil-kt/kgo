package rt

import (
	"reflect"
	"unsafe"
)

// A Kotlin array is an identity-bearing value, even when it has no elements.
// Go may alias all zero-sized allocations. Reserve storage for the identity
// without exposing an extra element through the slice length.
func OwnedArray[T any](items []T) []T {
	var zero T
	if unsafe.Sizeof(zero) == 0 {
		cell := new(struct {
			item  T
			guard byte
		})
		return unsafe.Slice(&cell.item, len(items))
	}
	if len(items) == 0 {
		return make([]T, 0, 1)
	}
	return items
}

func AllocateArray[A ~[]T, T any](length int) A {
	return OwnedArray(make(A, ArraySize(length)))
}

func IsArrayValue(v any) bool {
	if v == nil {
		return false
	}
	if _, ok := v.(sliceArgument); ok {
		return false
	}
	if _, ok := v.(arrayStorage); ok {
		return true
	}
	return reflect.TypeOf(v).Kind() == reflect.Slice
}

// Only the joint compiler uses these two operations. In the historical
// source backend a raw slice also represented a structural List. Here
// GoSlice goes through a tagged view at Kotlin object boundaries.
func ObjectEquals(left, right any) bool {
	if IsArrayValue(left) || IsArrayValue(right) {
		return SameReference(left, right)
	}
	return Equals(left, right)
}
func ObjectHash(value any) int {
	if isNilValue(value) {
		return 0
	}
	switch v := unbox(value).(type) {
	case uint8:
		return HashUByte(uint(v))
	case uint16:
		return HashUShort(uint(v))
	}
	if IsArrayValue(value) {
		s := reflect.ValueOf(originalIdentity(value))
		if s.IsNil() {
			return 0
		}
		return HashLong(int64(s.Pointer()))
	}
	return HashCode(value)
}

func ArrayShallowEqual(a, b any) bool {
	left, right := reflect.ValueOf(a), reflect.ValueOf(b)
	if !left.IsValid() || !right.IsValid() || left.IsNil() || right.IsNil() {
		return (!left.IsValid() || left.IsNil()) && (!right.IsValid() || right.IsNil())
	}
	if left.Len() != right.Len() {
		return false
	}
	for i := 0; i < left.Len(); i++ {
		if !ObjectEquals(left.Index(i).Interface(), right.Index(i).Interface()) {
			return false
		}
	}
	return true
}

func ArrayShallowHash[T any](values []T) int {
	if values == nil {
		return 0
	}
	hash := 1
	for _, v := range values {
		hash = HashCombine(hash, ObjectHash(v))
	}
	return hash
}

func listValuesEqual(values any, other any) bool {
	v, ok := other.(interface{ listElements() any })
	return ok && ArrayShallowEqual(values, v.listElements())
}
