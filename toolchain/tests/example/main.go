package main

import (
	"demo.local/mixed/host"
	"demo.local/mixed/orbit/left"
	"demo.local/mixed/orbit/right"
	"demo.local/mixed/words"
	"fmt"
)

// This is an unexported Go function. Rules.kt can call it in the same package.
func wrap(s string) string { return "[" + s + "]" }

// This calls into Kotlin, which calls back into Go until n reaches zero.
func goStep(n int) int {
	if n <= 0 {
		return 0
	}
	return KotlinStep(n-1) + 1
}

func main() {
	fmt.Println(Greet("Kotlin"), KotlinStep(7), words.Badge("GO"))
	fmt.Println(left.Hop(4), right.Hop(3), host.Entry(3), host.Bounce(23))
}
