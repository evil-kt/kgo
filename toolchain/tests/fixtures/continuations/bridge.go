package main

import "runtime"

func threadCount() int { return runtime.NumGoroutine() }

var stored map[string]int

func editNative(first, second map[string]int) map[string]int {
	first["z"]++
	second["x"] = first["z"] * 2
	delete(second, "a")
	stored = first
	return second
}

func goValue() int { return stored["x"] }
