package kgoabi

import "github.com/evil-kt/kgo/rt"

// Integer conversions truncate to a 32-bit Kotlin Int. Floating point
// inputs saturate first, including when later narrowed to a Byte or Short.
func NumberToInt(x any) int {
	switch n := x.(type) {
	case rt.KotlinNumber:
		return int(int32(n.ToInt()))
	case float32:
		return FromFloat(float64(n))
	case float64:
		return FromFloat(n)
	default:
		return Narrow(rt.NumberToLong(x))
	}
}
func NumberToByte(x any) int8 {
	if n, ok := x.(rt.KotlinNumber); ok {
		return n.ToByte()
	}
	return int8(NumberToInt(x))
}
func NumberToShort(x any) int16 {
	if n, ok := x.(rt.KotlinNumber); ok {
		return n.ToShort()
	}
	return int16(NumberToInt(x))
}
