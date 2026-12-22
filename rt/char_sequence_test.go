package rt

import (
	"strings"
	"testing"
)

type charWindow []rune

func (c charWindow) KLength() int                       { return len(c) }
func (c charWindow) KCharAt(i int) rune                 { return c[i] }
func (c charWindow) KSubSequence(a, b int) CharSequence { return c[a:b] }

func TestCharSequenceRetainsItsSource(t *testing.T) {
	var b strings.Builder
	var x CharSequence = &b
	b.WriteString("a")
	b.WriteString("😀")
	if !IsCharSequence(x) || CharLength(x) != 3 || CharAt(x, 2) != 0xde00 {
		t.Fatal(x)
	}
	if got := SequenceText(CharSubSequence(x, 1, 3)); got != "😀" {
		t.Fatal(got)
	}
	v := charWindow{'a', 'b', 'c'}
	sub := CharSubSequence(v, 1, 3)
	v[1] = 'x'
	if got := SequenceText(sub); got != "xc" {
		t.Fatal(got)
	}
	if AsCharSequence(75, false, true) != nil || !CharSequenceType(nil, true) {
		t.Fatal("cast")
	}
	var seen []rune
	for i, v := range CharUnits(x) {
		seen = append(seen, v)
		if i == 0 {
			b.WriteString("b")
		}
	}
	if len(seen) != 4 || seen[3] != 'b' {
		t.Fatal(seen)
	}
}
