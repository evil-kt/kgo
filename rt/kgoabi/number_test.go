package kgoabi

import (
	"math"
	"testing"
)

func TestBoxedNumberConversions(t *testing.T) {
	for _, test := range []struct {
		x    any
		want int
	}{
		{int64(math.MaxInt64), -1}, {int64(1) << 32, 0},
		{math.NaN(), 0}, {math.Inf(1), math.MaxInt32}, {float32(math.Inf(-1)), math.MinInt32},
		{1e10, math.MaxInt32}, {-1e10, math.MinInt32}, {-1234.9, -1234},
	} {
		if got := NumberToInt(test.x); got != test.want || NumberToShort(test.x) != int16(test.want) || NumberToByte(test.x) != int8(test.want) {
			t.Errorf("conversion of %v yielded %d, expected %d", test.x, got, test.want)
		}
	}
}
