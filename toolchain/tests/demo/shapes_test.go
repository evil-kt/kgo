package geometry

import "testing"

func TestAlias(t *testing.T) {
	p := Point{1, 2, 101}
	b := Edit(p)
	if p.X != 1 || p.Y != 2 || b != (Point{12, 5, 101}) {
		t.Fatal("alias", p, b)
	}
	if c := Construct(); c != (Point{4, 7, 0}) {
		t.Fatal("constructor", c)
	}
}
func TestNest(t *testing.T) {
	a := Frame{Point{1, 2, 101}, "red", 11}
	b := Nest(a)
	if b != (Frame{Point{41, 3, 101}, "red", 11}) || a.Anchor.X != 1 {
		t.Fatal(a, b)
	}
}
func TestMapOnce(t *testing.T) {
	events = ""
	m := Index{2: {Point{1, 2, 101}, "red", 11}}
	a := m[2]
	Update(m)
	if events != "MKR" || m[2] != (Frame{Point{6, 2, 101}, "red", 11}) || a.Anchor.X != 1 {
		t.Fatal(events, a, m)
	}
}
func TestSlicePostfix(t *testing.T) {
	events = ""
	s := make(Batch, 3)
	s[2] = Frame{Point{1, 2, 101}, "red", 11}
	old := Previous(s)
	if old != 2 || events != "K" || s[2] != (Frame{Point{1, 3, 101}, "red", 11}) {
		t.Fatal(events, s, old)
	}
}

func TestHolder(t *testing.T) {
	a := Frame{Point{1, 2, 101}, "red", 11}
	b := MutateProperty(a)
	if b.Anchor.X != 3 || a.Anchor.X != 1 || b.revision != 11 {
		t.Fatal(a, b)
	}
}
func TestAdd(t *testing.T) {
	events = ""
	m := make(Index)
	Direct(m)
	if events != "MKR" || m[2].Anchor.X != 5 {
		t.Fatal(events, m)
	}
}
func TestPre(t *testing.T) {
	events = ""
	s := make(Batch, 3)
	if v := Next(s); v != 1 || events != "K" || s[2].Anchor.X != 1 {
		t.Fatal(v, events, s)
	}
}
func TestOtherField(t *testing.T) {
	a := Frame{Point{1, 2, 101}, "red", 11}
	b := SetColor(a, "blue")
	if b.Color != "blue" || a.Color != "red" || b.Anchor != a.Anchor || b.revision != 11 {
		t.Fatal(a, b)
	}
}

func TestPropertyOnce(t *testing.T) {
	if n := PropertyCounts(Frame{}); n != 11 {
		t.Fatal("get/set count", n)
	}
}
func TestDecrement(t *testing.T) {
	if n := Decrease(Point{X: 5}); n != 533 {
		t.Fatal(n)
	}
}
func TestReplaceValue(t *testing.T) {
	f := Frame{Point{1, 2, 3}, "green", 19}
	r := MoveAttribute(f)
	if r != (Frame{Point{6, 8, 0}, "green", 19}) || f.Anchor.X != 1 {
		t.Fatal(f, r)
	}
}
func TestCompound(t *testing.T) {
	if f := Compound(Point{3, 10, 9}); f != (Point{8, 2, 9}) {
		t.Fatal(f)
	}
}
