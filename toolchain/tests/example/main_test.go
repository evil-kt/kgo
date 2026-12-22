package main

import (
	"demo.local/mixed/words"
	"testing"
)

func TestMixed(t *testing.T) {
	if msg := Greet("Kotlin"); msg != "[KOTLIN]" {
		t.Fatal(msg)
	}
	if n := KotlinStep(37); n != 37 {
		t.Fatal(n)
	}
	if b := words.Badge("GO"); b != "go!" {
		t.Fatal(b)
	}
}
