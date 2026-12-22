package kgoabi

import (
	"math"
	"testing"
	"unicode/utf16"
)

func TestInt32(t *testing.T) {
	const min, max = math.MinInt32, math.MaxInt32
	if Add(max, 1) != min || Sub(min, 1) != max || Mul(max, 2) != -2 || Div(min, -1) != min || Rem(min, -1) != 0 || Neg(min) != min || Inc(max) != min || Dec(min) != max {
		t.Fatal("signed overflow")
	}
	if Shl(1, 40) != 256 || Shr(-1, -1) != -1 || Ushr(-1, 1) != max || Ushr(-1, 32) != -1 || And(-1, 3) != 3 || Or(4, 3) != 7 || Xor(4, 7) != 3 || Inv(0) != -1 {
		t.Fatal("bit operations")
	}
	if Narrow(1<<32+7) != 7 || FromFloat(math.NaN()) != 0 || FromFloat(math.Inf(1)) != max || FromFloat(math.Inf(-1)) != min || FromFloat(-3.9) != -3 {
		t.Fatal("integer conversion")
	}
}

func TestUTF16(t *testing.T) {
	for _, s := range []string{"", "abc", "你😀好", "💡𐀀\uFFFF", "a\x00z", "\xff"} {
		units := utf16.Encode([]rune(s))
		if Length(s) != len(units) {
			t.Fatalf("length of %q", s)
		}
		for i, want := range units {
			if got := CodeUnit(s, i); got != rune(want) {
				t.Fatalf("%q[%d] = %x, want %x", s, i, got, want)
			}
		}
		for _, index := range []int{-1, len(units)} {
			func() {
				defer func() {
					if recover() == nil {
						t.Fatalf("index %d must fail on %q", index, s)
					}
				}()
				CodeUnit(s, index)
			}()
		}
	}
}
