package main

import (
	"fmt"
	"local.example/game/logic"
	"local.example/game/model"
)

func main() {
	a := model.Seed()
	b := logic.Move(a)
	users := model.Roster{1: b}
	logic.Patch(users)
	fmt.Println(a.Position.X, b.Position.X, users[1].Position.Y, users[1].Position.Owner())
}
