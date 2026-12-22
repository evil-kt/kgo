package main

import (
	"local.example/game/logic"
	"local.example/game/model"
	"testing"
)

func TestNativeTypes(t *testing.T) {
	a := model.Seed()
	var b model.Player = logic.Move(a)
	if a.Position.X != 4 || b.Position.X != 7 || b.Position.Y != 6 || b.Position.Owner() != "origin" || b.Level != 9 {
		t.Fatal(a, b)
	}
	var vec model.Vec = logic.Vector()
	if vec.X != 11 || vec.Y != 12 {
		t.Fatal(vec)
	}
}
func TestNestedMap(t *testing.T) {
	users := model.Roster{1: model.Seed()}
	snapshot := users[1]
	logic.Patch(users)
	if users[1].Position.Y != 7 || snapshot.Position.Y != 6 || users[1].Position.Owner() != "origin" {
		t.Fatal(snapshot, users[1])
	}
}
