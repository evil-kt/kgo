package rt

import (
	"math"
	"slices"
	"strconv"
	"testing"
)

func TestGoScalarBounds(t *testing.T) {
	if FromGoInt(math.MinInt32) != math.MinInt32 || FromGoInt(math.MaxInt32) != math.MaxInt32 ||
		FromGoUInt(math.MaxUint32) != math.MaxUint32 || FromGoRune(0xffff) != 0xffff ||
		FromGoRune(0xd800) != 0xd800 {
		t.Fatal("valid Kotlin boundary value changed")
	}
	for _, n := range []rune{-1, 0x10000, '😀'} {
		if e := panicValue(func() { FromGoRune(n) }); e == nil {
			t.Fatalf("accepted %d as one UTF-16 unit", n)
		} else if _, ok := e.(IllegalArgumentException); !ok {
			t.Fatalf("unexpected rune failure %T", e)
		}
	}
	if got := RuneCodes("a😀中"); !slices.Equal(got, []int{97, 128512, 20013}) {
		t.Fatalf("code points = %v", got)
	}
	if strconv.IntSize == 64 {
		for _, n := range []int64{math.MinInt32 - 1, math.MaxInt32 + 1, 1<<32 + 7} {
			if _, ok := panicValue(func() { FromGoInt(int(n)) }).(ArithmeticException); !ok {
				t.Fatalf("accepted %d as Int", n)
			}
		}
		n := uint64(1 << 32)
		if _, ok := panicValue(func() { FromGoUInt(uint(n)) }).(ArithmeticException); !ok {
			t.Fatalf("accepted %d as UInt", n)
		}
	}
}

func TestGoSliceChecksReadLiveStorage(t *testing.T) {
	if NullableCheckedGoSliceList(nil, FromGoRune) != nil {
		t.Fatal("null slice changed into a non-null list")
	}
	raw := []rune{'A', 'B'}
	view := CheckedGoSliceList(raw, FromGoRune)
	if view.Get(1) != 'B' {
		t.Fatal("wrong initial value")
	}
	part := view.backing.(*sliceStorage[rune]).window(1, 2).(*KList[rune])
	raw[1] = '😀'
	for _, read := range []func(){
		func() { view.Get(1) },
		func() { part.Get(0) },
		func() { view.backing.(*sliceStorage[rune]).readAny(1) },
	} {
		if _, ok := panicValue(read).(IllegalArgumentException); !ok {
			t.Fatal("slice view lost the rune check")
		}
	}
	if GoSliceList([]int32{128512}).Get(0) != 128512 {
		t.Fatal("an int32 projection was treated as a Char")
	}
}
