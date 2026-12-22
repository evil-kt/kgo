package kgoabi

import "testing"

func TestUTF16Arithmetic(t *testing.T) {
	for c := range 65536 {
		v := rune(c)
		if CharInc(CharDec(v)) != v || ToChar(c-65536) != v || ToChar(c+65536) != v {
			t.Fatal(c)
		}
		for _, offset := range []int{1, -1, 65536, -2147483648, 2147483647} {
			if CharAdd(v, offset) != rune((c+offset)&65535) || CharSub(v, offset) != rune((c-offset)&65535) {
				t.Fatal(c, offset)
			}
		}
	}
}
