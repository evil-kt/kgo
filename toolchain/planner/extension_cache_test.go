package main

import "testing"

func TestCacheIncludesCoroutineExtensions(t *testing.T) {
	library := t.TempDir()
	key := func(api string) [32]byte {
		t.Helper()
		t.Setenv("KGO_COROUTINES_API", api)
		value, err := kotlinKey(library, nil)
		if err != nil {
			t.Fatal(err)
		}
		return value
	}
	previous := key("1.8.0")
	current := key("1.11.0")
	if previous == current || key("1.8.0") != previous {
		t.Fatal("extension selections did not have stable, independent keys")
	}
}

func TestCacheDiagnosticsKeepsOnlyCompilerOutput(t *testing.T) {
	input := []byte("kgo: binding io, net/url\nUse.kt:4:2: warning: keep kgo: here\nkgo: optional trace\n  detail without newline")
	want := "Use.kt:4:2: warning: keep kgo: here\n  detail without newline"
	if got := string(cacheDiagnostics(input)); got != want {
		t.Fatalf("%q, want %q", got, want)
	}
	if len(cacheDiagnostics([]byte("kgo: binding io\n"))) != 0 {
		t.Fatal("cached a trace line")
	}
}
