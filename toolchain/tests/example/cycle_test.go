package main

import (
	"demo.local/mixed/bridge"
	"demo.local/mixed/compute"
	"demo.local/mixed/host"
	"demo.local/mixed/orbit/left"
	"demo.local/mixed/orbit/right"
	"demo.local/mixed/tailkt"
	"testing"
)

func TestKotlinRing(t *testing.T) {
	if got := left.Hop(4); got != "LRLRL" {
		t.Fatal(got)
	}
	if got := right.Hop(3); got != "RLRL" {
		t.Fatal(got)
	}
}
func TestGoThroughKotlin(t *testing.T) {
	old := host.Calls()
	if got := host.Entry(3); got != 13 {
		t.Fatal(got)
	}
	if got := compute.Adjust(5); got != 21 {
		t.Fatal(got)
	}
	if got := tailkt.Finish(8); got != 16 {
		t.Fatal(got)
	}
	if got := bridge.Forward(4); got != 9 {
		t.Fatal(got)
	}
	if diff := host.Calls() - old; diff != 6 {
		t.Fatalf("shared calls = %d", diff)
	}
	if got := host.Bounce(23); got != 23 {
		t.Fatal(got)
	}
	if got := compute.Ping(32); got != 32 {
		t.Fatal(got)
	}
}
func TestSharedIdentity(t *testing.T) {
	var token host.Token = bridge.TokenOf(21)
	if token.Twice() != 42 {
		t.Fatal(token)
	}
}
