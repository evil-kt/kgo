package main

import "testing"

func TestReadAndEdit(t *testing.T) {
	if Records("") != nil {
		t.Fatal("expected an empty CSV to yield a nil slice")
	}
	rows := Records("Ada,42\nBob,7\n")
	first := &rows[0][0]
	if Show(rows) != "Grace, Bob" || first != &rows[0][0] || *first != "Grace" {
		t.Fatal("the Go and Kotlin views must share elements")
	}
}
