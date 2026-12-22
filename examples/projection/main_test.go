package main

import (
	"fmt"
	"io"
	"net/url"
	"testing"

	"github.com/google/uuid"
)

const first = "6ba7b810-9dad-11d1-80b4-00c04fd430c8"
const second = "12345678-1234-1234-1234-123456789abc"

func TestNamedArray(t *testing.T) {
	var id uuid.UUID = Decode(first)
	other := WithFirstByte(id)
	if !Same(id, id) || Same(id, other) || other[0] != 7 || id[0] != 0x6b || ViaAddress(first) != id {
		t.Fatalf("identity or indexing: %v %v", id, other)
	}
	if got := Edit(first, second); got != first+"|"+second {
		t.Fatal(got)
	}
}
func TestErrorViews(t *testing.T) {
	for _, s := range []string{first, "invalid", first[:34] + "zz"} {
		id, err := uuid.Parse(s)
		// Compare the complete Go result, including any value on failure.
		if got := Observed(s); got != fmt.Sprint(id, "|", err != nil) {
			t.Fatalf("lost partial result: %s", got)
		}
		if Valid(s) != (err == nil) || FailsWithGoError(s) != (err != nil) {
			t.Fatalf("incorrect error view for %q", s)
		}
	}
}
func TestStructAndPointer(t *testing.T) {
	var pointer *url.URL = OpenUrl("https://original.example/a")
	var value url.URL = WithHost(*pointer, "copy.example")
	if pointer.Host != "original.example" {
		t.Fatal("copy mutated the original")
	}
	ChangeHost(pointer, "new.example")
	if value.Host != "copy.example" || pointer.Host != "new.example" {
		t.Fatal(value.Host, pointer.Host)
	}
}

type partial struct{}

func (partial) Read(b []byte) (int, error) { return copy(b, "last"), io.EOF }
func TestReader(t *testing.T) {
	if got := ReadChunk(partial{}); got != "last|true" {
		t.Fatal(got)
	}
}

func TestKotlinImplementation(t *testing.T) {
	var input io.Reader = CreateReader()
	b := make([]byte, 4)
	n, err := input.Read(b)
	if n != 1 || b[0] != 'A' || err != io.EOF || !CheckViews(input) {
		t.Fatalf("Kotlin Read returned %q, %d, %v", b, n, err)
	}
}
