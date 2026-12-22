package main

import "testing"

// Adapting a Kotlin class at a call site must not change its ordinary
// method signature for unrelated Go clients.
type originalAPI interface {
	Adjust(int, int) int
	Split(int) (int, string)
}

var _ originalAPI = (*Local)(nil)

func TestProjection(t *testing.T) {
	CheckAliases()
	CheckInterfaces()
	CheckFunctions()
	CheckLocal()
	if NewTextMethod().String() != "declared" || NewKotlinText().String() != "override" ||
		NewDualText().String() != "go" || NewDualText().Plain() != "other" {
		t.Fatal("String must select the same method from both languages")
	}
	x := NewLocal(7)
	if a, b := x.Split(41); a != 42 || b != "ok" {
		t.Fatal(a, b)
	}
	if x.Adjust(10, 12) != 22 {
		t.Fatal("unexpected receiver")
	}
}
