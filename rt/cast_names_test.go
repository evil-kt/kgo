package rt

import (
	"io/fs"
	"testing"
)

type wirePacket struct{}

func (*wirePacket) String() string { panic("diagnostic called the user's toString") }

type namelessPayload struct{}

func TestFailedCastUsesKotlinClassifier(t *testing.T) {
	RegisterKotlinType(new(wirePacket), "example.Packet")
	RegisterKotlinType(new(namelessPayload), "")
	tests := []struct {
		value any
		name  string
	}{
		{new(wirePacket), "example.Packet"},
		{new(namelessPayload), "<anonymous>"},
		{new(fs.PathError), "*fs.PathError"},
		{42, "kotlin.Int"},
		{Ptr("sample"), "kotlin.String"},
		{[]int{2}, "kotlin.IntArray"},
		{ReferenceArray([]int{1}), "kotlin.Array"},
		{NewIllegalStateException(nil, nil), "kotlin.IllegalStateException"},
	}
	for _, tc := range tests {
		got := mustPanicWith(func() { As[bool](tc.value, "kotlin.Boolean") })
		want := "ClassCastException: " + tc.name + " cannot be cast to kotlin.Boolean"
		if got != want {
			t.Errorf("%T: %q, want %q", tc.value, got, want)
		}
	}
	var empty *wirePacket
	got := mustPanicWith(func() { As[bool](empty, "kotlin.Boolean") })
	if got != "NullPointerException: null cannot be cast to non-null type kotlin.Boolean" {
		t.Error(got)
	}
}
