package main

import "fmt"

func Change(name string, values ...int) string {
	if len(values) > 0 {
		values[0]++
	}
	return fmt.Sprint(name, "=", values)
}
func Count(values ...string) int {
	if len(values) > 0 {
		values[0] = "modified"
	}
	return len(values)
}
