package rt

import "math"

// Go keeps int/uint at the native width. Check values at the Kotlin boundary
// before a wider value can change meaning in arithmetic, comparisons or hashes.
func FromGoInt(n int) int {
	if n < math.MinInt32 || n > math.MaxInt32 {
		panic(NewArithmeticException(Ptr("Go int out of range for kotlin.Int: "+ToString(n)), nil))
	}
	return n
}

func FromGoUInt(n uint) uint {
	if n > math.MaxUint32 {
		panic(NewArithmeticException(Ptr("Go uint out of range for kotlin.UInt: "+ToString(n)), nil))
	}
	return n
}

// A rune can be a supplementary code point. Char holds one UTF-16 code unit.
func FromGoRune(n rune) rune { return CheckedChar(int(n)) }

// RuneCodes is the explicit Go code-point view. Supplementary characters
// occupy one Int in this view and two Char values in Kotlin String indexing.
func RuneCodes(s string) []int {
	out := make([]int, 0, len(s))
	for _, r := range s {
		out = append(out, int(r))
	}
	return out
}
