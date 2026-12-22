package main

import (
	"testing"

	"github.com/evil-kt/kgo/rt"
)

func TestMainDispatch(t *testing.T) {
	initial := rt.MainDispatcher()
	for i := 0; i < 3; i++ {
		text, turns := runUI("hello")
		if text != "rendered HELLO" || turns < 2 {
			t.Fatalf("result=%q, event loop processed %d tasks", text, turns)
		}
		if rt.MainDispatcher() != initial {
			t.Fatal("main dispatcher outlived the host")
		}
	}
}
