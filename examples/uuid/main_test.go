package main

import (
	"strings"
	"testing"

	"github.com/google/uuid"
)

func TestNativeUUID(t *testing.T) {
	id := NextId()
	if uuid.Validate(id) != nil || strings.ToUpper(id) != id || id[14] != '4' {
		t.Fatalf("expected an uppercase v4 UUID, got %q", id)
	}
}
