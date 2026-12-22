package main

import "testing"

func TestInterop(t *testing.T) {
	if got := FromGo("Go"); got != "Hello, Go" {
		t.Fatal(got)
	}
	if got := FromKotlin("client"); got != "CLIENT" {
		t.Fatal(got)
	}
}
