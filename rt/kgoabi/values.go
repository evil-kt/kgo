// Package kgoabi implements Kotlin/Go operations whose results would otherwise
// depend on the size of a Go int or on the byte length of a Go string.
package kgoabi

import (
	"github.com/evil-kt/kgo/rt/internal/text16"
	"math"

	"github.com/evil-kt/kgo/rt"
)

// Keep the existing Go int calling convention while computing with int32.
// The Go compiler may inline these small functions. The parameter boundary
// also prevents Go constant evaluation from rejecting a legal Kotlin wrap.
func Add(a, b int) int   { return int(int32(a) + int32(b)) }
func Sub(a, b int) int   { return int(int32(a) - int32(b)) }
func Mul(a, b int) int   { return int(int32(a) * int32(b)) }
func Div(a, b int) int   { return int(int32(a) / int32(b)) }
func Rem(a, b int) int   { return int(int32(a) % int32(b)) }
func Neg(a int) int      { return int(-int32(a)) }
func Inc(a int) int      { return int(int32(a) + 1) }
func Dec(a int) int      { return int(int32(a) - 1) }
func Shl(a, b int) int   { return int(int32(a) << (b & 31)) }
func Shr(a, b int) int   { return int(int32(a) >> (b & 31)) }
func Ushr(a, b int) int  { return int(int32(uint32(a) >> (b & 31))) }
func And(a, b int) int   { return int(int32(a) & int32(b)) }
func Or(a, b int) int    { return int(int32(a) | int32(b)) }
func Xor(a, b int) int   { return int(int32(a) ^ int32(b)) }
func Inv(a int) int      { return int(^int32(a)) }
func Narrow(n int64) int { return int(int32(n)) }
func FromFloat(n float64) int {
	switch {
	case math.IsNaN(n):
		return 0
	case n >= math.MaxInt32:
		return math.MaxInt32
	case n <= math.MinInt32:
		return math.MinInt32
	}
	return int(int32(n))
}

// Length and CodeUnit use UTF-16 coordinates for Kotlin strings.
func Length(s string) int { return text16.Length(s) }
func CodeUnit(s string, index int) rune {
	if c, ok := text16.At(s, index); ok {
		return c
	}
	panic(rt.NewIndexOutOfBoundsException(nil, nil))
}
