// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

// Kotlin's `Number` (P-352) is an `any` that holds the value of one of its subclasses: an int8 (Byte), int16 (Short), int (Int), int64 (Long),
// float32 (Float) or float64 (Double). A rune (Char), an unsigned integer and a value class are no Number, as in Kotlin.

// KotlinNumber supplies the six abstract conversion methods for a Kotlin
// class extending Number. Its marker excludes unrelated Go method sets.
type KotlinNumber interface {
	KotlinNumber()
	ToByte() int8
	ToShort() int16
	ToInt() int
	ToLong() int64
	ToFloat() float32
	ToDouble() float64
}

const numberType = "kotlin.Number"

// IsNumber is Kotlin's `x is Number`: whether x holds a Byte, Short, Int, Long, Float or Double. The nil interface (null) is no Number.
func IsNumber(x any) bool {
	switch x.(type) {
	case int8, int16, int, int64, float32, float64, KotlinNumber:
		return true
	}
	return false
}

// IsNumberOrNil is Kotlin's `x is Number?`: true for null, else IsNumber.
func IsNumberOrNil(x any) bool { return x == nil || IsNumber(x) }

// AsNumber is Kotlin's `x as Number`: x when it is a Number, the NullPointerException of As for null, a ClassCastException for anything else.
func AsNumber(x any) any {
	if !IsNumber(x) {
		notNumber(x)
	}
	return x
}

// AsNumberOrNil is Kotlin's `x as? Number`: x when it is a Number, else nil (null).
func AsNumberOrNil(x any) any {
	if !IsNumber(x) {
		return nil
	}
	return x
}

// AsNumberOrNilCast is Kotlin's `x as Number?`: nil for null, x when it is a Number, a ClassCastException for anything else.
func AsNumberOrNilCast(x any) any {
	if x == nil {
		return nil
	}
	return AsNumber(x)
}

// notNumber panics as a failed `x as Number` (As): a NullPointerException for null, a ClassCastException for a value of any other type.
func notNumber(x any) {
	castFail(x, numberType)
}

// NumberToInt preserves a subclass override, truncates integers and saturates floating-point values.
func NumberToInt(x any) int {
	switch n := x.(type) {
	case KotlinNumber:
		return int(int32(n.ToInt()))
	case float32:
		return DoubleToInt(float64(n))
	case float64:
		return DoubleToInt(n)
	default:
		return int(int32(NumberToLong(x)))
	}
}

// NumberToByte narrows the Int result unless the subclass supplies its own conversion.
func NumberToByte(x any) int8 {
	if n, ok := x.(KotlinNumber); ok {
		return n.ToByte()
	}
	return int8(NumberToInt(x))
}

// NumberToShort follows the same conversion order as NumberToByte.
func NumberToShort(x any) int16 {
	if n, ok := x.(KotlinNumber); ok {
		return n.ToShort()
	}
	return int16(NumberToInt(x))
}

// NumberToLong is Kotlin's `Number.toLong()`: an integer widened, a Float or Double truncated toward zero with the saturation and NaN rule of DoubleToLong.
func NumberToLong(x any) int64 {
	switch v := x.(type) {
	case KotlinNumber:
		return v.ToLong()
	case int8:
		return int64(v)
	case int16:
		return int64(v)
	case int:
		return int64(v)
	case int64:
		return v
	case float32:
		return DoubleToLong(float64(v))
	case float64:
		return DoubleToLong(v)
	}
	notNumber(x)
	return 0
}

// NumberToFloat is Kotlin's `Number.toFloat()`: the nearest float32.
func NumberToFloat(x any) float32 {
	switch v := x.(type) {
	case KotlinNumber:
		return v.ToFloat()
	case float32:
		return v
	case float64:
		return float32(v)
	}
	return float32(NumberToLong(x))
}

// NumberToDouble is Kotlin's `Number.toDouble()`: the nearest float64 (exact for a Float and for an integer up to 2^53).
func NumberToDouble(x any) float64 {
	switch v := x.(type) {
	case KotlinNumber:
		return v.ToDouble()
	case float32:
		return float64(v)
	case float64:
		return v
	}
	return float64(NumberToLong(x))
}
