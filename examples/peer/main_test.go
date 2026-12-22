package main

import "testing"

func TestPeerCall(t *testing.T) {
	if n := Answer(); n != 42 {
		t.Fatalf("got %d", n)
	}
}
