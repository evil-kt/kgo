package rt

import (
	"math"
	"math/bits"
)

// Kotlin rounds halfway values toward positive infinity. In particular,
// x+0.5 need not be representable, so avoid adding it unconditionally.
func rounded(x float64) float64 {
	if math.IsNaN(x) {
		panic(NewIllegalArgumentException(Ptr("Cannot round NaN value."), nil))
	}
	lo := math.Floor(x)
	if x-lo >= 0.5 {
		return lo + 1
	}
	return lo
}
func RoundInt(x float64) int {
	n := rounded(x)
	if n >= math.MaxInt32 {
		return math.MaxInt32
	}
	if n <= math.MinInt32 {
		return math.MinInt32
	}
	return int(n)
}
func RoundLong(x float64) int64 {
	n := rounded(x)
	if n >= math.MaxInt64 {
		return math.MaxInt64
	}
	if n <= math.MinInt64 {
		return math.MinInt64
	}
	return int64(n)
}
func ULP64(x float64) float64 {
	x = math.Abs(x)
	if math.IsNaN(x) || math.IsInf(x, 1) {
		return x
	}
	if x == math.MaxFloat64 {
		return x - math.Nextafter(x, 0)
	}
	return math.Nextafter(x, math.Inf(1)) - x
}
func ULP32(x float32) float32 {
	if x < 0 {
		x = -x
	}
	if math.IsNaN(float64(x)) || math.IsInf(float64(x), 1) {
		return x
	}
	if x == math.MaxFloat32 {
		return x - math.Nextafter32(x, 0)
	}
	return math.Nextafter32(x, float32(math.Inf(1))) - x
}
func FloatBits(x float32) int {
	if math.IsNaN(float64(x)) {
		return 0x7fc00000
	}
	return FloatRawBits(x)
}
func DoubleBits(x float64) int64 {
	if math.IsNaN(x) {
		return 0x7ff8000000000000
	}
	return DoubleRawBits(x)
}
func FloatRawBits(x float32) int     { return int(int32(math.Float32bits(x))) }
func DoubleRawBits(x float64) int64  { return int64(math.Float64bits(x)) }
func FloatFromBits(v int) float32    { return math.Float32frombits(uint32(v)) }
func DoubleFromBits(v int64) float64 { return math.Float64frombits(uint64(v)) }
func LogBase(x, base float64) float64 {
	if base <= 0 || base == 1 {
		return math.NaN()
	}
	return math.Log(x) / math.Log(base)
}
func FloorDiv64(a, b int64) int64 {
	q, r := a/b, a%b
	if r != 0 && (a < 0) != (b < 0) {
		q--
	}
	return q
}
func FloorMod64(a, b int64) int64 {
	r := a % b
	if r != 0 && (a < 0) != (b < 0) {
		r += b
	}
	return r
}
func FloorModFloat(a, b float64) float64 {
	r := math.Mod(a, b)
	if r != 0 && (r < 0) != (b < 0) {
		r += b
	}
	return r
}
func Int32Result(x int64) int { return int(int32(x)) }

// The Go ABI exposes Int/UInt as int/uint, but their bit width is 32.
type binaryInteger interface {
	~int8 | ~int16 | ~int | ~int64 | ~uint8 | ~uint16 | ~uint | ~uint64
}

func lowBits[T binaryInteger](v T, width int) uint64   { return uint64(v) & (uint64(1)<<width - 1) }
func CountOneBits[T binaryInteger](v T, width int) int { return bits.OnesCount64(lowBits(v, width)) }
func LeadingZeros[T binaryInteger](v T, width int) int { return width - bits.Len64(lowBits(v, width)) }
func TrailingZeros[T binaryInteger](v T, width int) int {
	return min(width, bits.TrailingZeros64(lowBits(v, width)))
}
func fromBits[T binaryInteger](v uint64, width int) T {
	if width == 32 && ^T(0) < 0 {
		return T(int32(v))
	}
	return T(v)
}
func HighestBit[T binaryInteger](v T, width int) T {
	if v == 0 {
		return 0
	}
	return fromBits[T](uint64(1)<<(width-LeadingZeros(v, width)-1), width)
}
func LowestBit[T binaryInteger](v T, width int) T {
	x := lowBits(v, width)
	return fromBits[T](x&-x, width)
}
func Rotate[T binaryInteger](v T, width, n int) T {
	x := lowBits(v, width)
	n &= width - 1
	return fromBits[T](lowBits(x<<n|x>>(width-n), width), width)
}

// NarrowFloat performs the same IEEE conversion even for a literal outside
// the finite range of a Go float32 constant.
func NarrowFloat(value float64) float32 { return float32(value) }

// Kotlin follows the JVM special cases for powers of 1 and -1.
func KotlinPow(x, y float64) float64 {
	if y == 0 {
		return 1
	}
	if math.IsNaN(y) || math.IsInf(y, 0) && math.Abs(x) == 1 {
		return math.NaN()
	}
	return math.Pow(x, y)
}

// exp(x) can overflow even though exp(x)/2 remains finite. Compute two
// half powers far from zero, where the exp(-abs(x)) term is negligible.
func largeHyperbolic(x float64) float64 {
	e := math.Exp(math.Abs(x) * 0.5)
	return (0.5 * e) * e
}
func KotlinSinh(x float64) float64 {
	a := math.Abs(x)
	if a > 22 {
		return math.Copysign(largeHyperbolic(x), x)
	}
	if a < 0.0001 {
		return x + x*x*x/6
	}
	return math.Sinh(x)
}
func KotlinCosh(x float64) float64 {
	if math.Abs(x) > 22 {
		return largeHyperbolic(x)
	}
	return math.Cosh(x)
}
func KotlinAsinh(x float64) float64 {
	if math.Abs(x) < 0.0001 {
		return x - x*x*x/6
	}
	return math.Asinh(x)
}
