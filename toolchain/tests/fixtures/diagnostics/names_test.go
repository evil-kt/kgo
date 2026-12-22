package main

import "testing"

// Source names in stack traces must not change the Go API.
func TestNames(t *testing.T) {
	var handler func() = NativeHandler
	var method func(*Worker[int]) = (*Worker[int]).NativeMethod
	if __kgoSource0 != 7 || handler == nil || method == nil {
		t.Fatal("missing public function or method")
	}
}
