package rt

import (
	"slices"
	"unsafe"
)

// The only instantiations below pair a signed and unsigned type of exactly
// the same size and alignment. The GC sees no pointers in either element.
type arrayWord interface {
	int | uint | int16 | uint16 | int64 | uint64
}

func reinterpretWords[Dst, Src arrayWord](x []Src) []Dst {
	var from Src
	var to Dst
	if unsafe.Sizeof(from) != unsafe.Sizeof(to) || unsafe.Alignof(from) != unsafe.Alignof(to) {
		panic("array view: width mismatch")
	}
	if x == nil {
		return nil
	}
	return unsafe.Slice((*Dst)(unsafe.Pointer(unsafe.SliceData(x))), cap(x))[:len(x)]
}
func AsInts(v []uint) []int        { return reinterpretWords[int](v) }
func AsUInts(v []int) []uint       { return reinterpretWords[uint](v) }
func AsLongs(v []uint64) []int64   { return reinterpretWords[int64](v) }
func AsULongs(v []int64) []uint64  { return reinterpretWords[uint64](v) }
func AsShorts(v []uint16) []int16  { return reinterpretWords[int16](v) }
func AsUShorts(v []int16) []uint16 { return reinterpretWords[uint16](v) }

// Kotlin Int and UInt expose 32 bits. Go's int carrier is wider on amd64
// and arm64. Copies leaving a shared array normalize the extension bits.
func NormalizeInts[T int | uint](v []T) []T {
	if v == nil {
		return nil
	}
	out := make([]T, len(v))
	for i, x := range v {
		switch any(x).(type) {
		case uint:
			out[i] = T(uint32(x))
		default:
			out[i] = T(int32(x))
		}
	}
	return out
}

func ArrayContentEqual[T any](a, b []T) bool {
	if (a == nil) != (b == nil) {
		return false
	}
	return slices.EqualFunc(a, b, func(x, y T) bool { return Equals(x, y) })
}

func ArrayContentHash[T any](a []T) int {
	if a == nil {
		return 0
	}
	h := 1
	for _, x := range a {
		var code int
		switch v := any(x).(type) {
		case uint8:
			code = int(int8(v))
		case uint16:
			code = int(int16(v))
		default:
			code = HashCode(x)
		}
		h = HashCombine(h, code)
	}
	return h
}

func ArrayContentText[T any](v []T) string {
	if v == nil {
		return "null"
	}
	return listText(v, v)
}
