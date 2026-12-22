package rt

import (
	"slices"
	"testing"
)

func TestSharedListViews(t *testing.T) {
	owner := ListOf(1, 2, 3, 4)
	reverse := owner.AsReversed()
	owner.Add(5)
	reverse.Insert(1, 6)
	reverse.Set(0, 9)
	if !slices.Equal(owner.Values(), []int{1, 2, 3, 4, 6, 9}) {
		t.Fatal(owner)
	}
	view := reverse.SubList(1, 4)
	view.Add(8)
	view.RemoveAt(0)
	if !slices.Equal(owner.Values(), []int{1, 2, 8, 3, 4, 9}) {
		t.Fatal(owner)
	}
	view.Sort()
	if !slices.Equal(owner.Values(), []int{1, 2, 8, 4, 3, 9}) {
		t.Fatal(owner)
	}
	view.Clear()
	if !slices.Equal(owner.Values(), []int{1, 2, 9}) {
		t.Fatal(owner)
	}
}
