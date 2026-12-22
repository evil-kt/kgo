package main

import (
	"testing"

	"demo.local/scores/score"
)

func TestBothClients(t *testing.T) {
	if Summary(40) != "Kotlin 42" || score.Total(-4, 2) != 0 {
		t.Fatal("unexpected score")
	}
}
