package main

import "testing"

func TestAmiGos(t *testing.T) {
	if got := Score(); got != 42 {
		t.Fatalf("Score() = %d", got)
	}
}
