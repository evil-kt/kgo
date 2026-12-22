package main

import (
	"testing"

	"arena.local/demo/identity"
	"arena.local/demo/rules"
	"arena.local/demo/world"
)

func TestMixedWriteback(t *testing.T) {
	players := world.Roster{1: world.Join("Ada")}
	before := players[1]
	m := NewMatch(players)
	if n := m.Advance(5); n != 16 {
		t.Fatalf("got %d, expected 16", n)
	}
	if x := rules.Step(players, 2); x != 20 {
		t.Fatalf("step returned %d", x)
	}
	p := players[1]
	if before.Position.X != 10 || p.Position.X != 20 || p.Position.Y != 4 || p.Name != "Ada" || p.Position.Owner() != "server" {
		t.Fatalf("bad copy or writeback: %#v -> %#v", before, p)
	}
}

// Store the pointers in a map so all empty instances escape.
func TestEmptyIdentity(t *testing.T) {
	alive := make(map[*identity.Token]bool)
	for i := 0; i < 100; i++ {
		a, b := identity.NewToken(), identity.NewToken()
		if identity.SameToken(a, b) || !identity.SameToken(a, a) {
			t.Fatal("incorrect reference equality")
		}
		alive[a], alive[b] = true, true
	}
	if len(alive) != 200 {
		t.Fatalf("only %d distinct tokens", len(alive))
	}
}

func TestClassAccessors(t *testing.T) {
	c := identity.NewCounter(4, 8)
	other := c
	other.Increment()
	if c.Id() != 4 || c.Score() != 9 {
		t.Fatalf("wrong properties: %#v", c)
	}
	other.SetScore(20)
	if c.Score() != 20 || !identity.SameCounter(c, other) {
		t.Fatal("alias lost the object")
	}
}

func TestDataClass(t *testing.T) {
	a := identity.NewUser(1, "Ada")
	b := identity.Duplicate(a)
	if !identity.EqualUser(a, b) || identity.SameUser(a, b) {
		t.Fatal("copy identity")
	}
	b.SetName("Li")
	if a.Name() != "Ada" || identity.EqualUser(a, b) {
		t.Fatal("copy write affected original")
	}
}

func TestDispatch(t *testing.T) {
	child := identity.NewChild("Ada")
	var parent identity.Parent = child
	var named identity.Named = child
	if parent.Identity() != child || parent.Call() != "Ada" || named.Label() != "Ada" {
		t.Fatal("lost dynamic receiver")
	}
}

func TestNativeMethodsAndImports(t *testing.T) {
	players := world.Roster{1: world.Join("Ada")}
	if got := rules.OwnerOf(players); got != "server" {
		t.Fatalf("Go value receiver: %q", got)
	}
	if got := Label("Ada", -3); got != "ADA@-3" {
		t.Fatalf("Go packages: %q", got)
	}
}

func TestPrivateSetter(t *testing.T) {
	ticket := identity.NewTicket()
	ticket.Use()
	if ticket.Uses() != 1 {
		t.Fatal("private update did not run")
	}
	if _, exposed := any(ticket).(interface{ SetUses(int) }); exposed {
		t.Fatal("a private setter was exported to Go")
	}
}
