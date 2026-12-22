package main

import "testing"

// Plain Go callers use []T and [][]T. Type-check the exported ABI directly.
var _ func([]string) []string = EditWords
var _ func([][]string) [][]string = EditMatrix

func TestSliceABI(t *testing.T) {
	if EditWords(nil) != nil || EditWords([]string{}) == nil {
		t.Fatal("nil and empty collapsed")
	}
	v := make([]string, 1, 3)
	if w := EditWords(v); cap(w) != 3 || &w[0] != &v[0] || v[0] != "edited" {
		t.Fatal("copied slice")
	}
	m := [][]string{{"test"}, nil}
	got := EditMatrix(m)
	if &got[0] != &m[0] || m[0][0] != "edited" || m[1][0] != "second" {
		t.Fatal("matrix write did not reach Go")
	}
}
