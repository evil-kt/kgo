package rt

import (
	"math"
	"testing"
)

type unreadableText struct{ n int }

func (v unreadableText) KLength() int                       { return v.n }
func (v unreadableText) KCharAt(int) rune                   { panic("read before checking capacity") }
func (v unreadableText) KSubSequence(int, int) CharSequence { panic("unexpected slice") }

func TestBuilderUnitCapacity(t *testing.T) {
	b := NewStringBuilder(3)
	b.Append("a😀", false)
	if b.Cap() != 3 || b.Len() != 3 || b.KCharAt(2) != 0xde00 {
		t.Fatal(b.Cap(), b.Len())
	}
	b.KAppendChar('!')
	if b.Cap() != 8 {
		t.Fatal(b.Cap())
	}
	b.TrimToSize()
	b.SetLength(2)
	b.SetLength(4)
	if b.Cap() != 4 || b.KCharAt(2) != 0 || b.KCharAt(3) != 0 {
		t.Fatal(b.Cap(), b.units)
	}
	b.Clear().AppendSequence("abcd", false).InsertRange(1, b, 1, 4)
	if b.String() != "abcdbcd" {
		t.Fatal(b.String())
	}
	b.Clear().Append("xyz", false).AppendSequence(b, false)
	if b.String() != "xyzxyz" {
		t.Fatal(b.String())
	}
	b.Clear().Append("x😀y", false).Reverse()
	if b.String() != "y😀x" {
		t.Fatal(b.String())
	}
}
func TestBuilderLengthBeforeReading(t *testing.T) {
	b := StringBuilderFrom("hello")
	huge := unreadableText{math.MaxInt32 - 4}
	for _, apply := range []func(){
		func() { b.AppendSequence(huge, false) },
		func() { b.InsertSequence(2, huge) },
		func() { b.KAppendRange(huge, 0, huge.n) },
	} {
		func() {
			defer func() {
				if r := recover(); r == nil {
					t.Error("no length error")
				} else if _, ok := r.(Error); !ok {
					t.Errorf("unexpected %v", r)
				}
			}()
			apply()
		}()
		if b.String() != "hello" {
			t.Fatal("modified on failure")
		}
	}
}
