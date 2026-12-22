package world

import "arena.local/demo/rules"

type Vec struct {
	X, Y  int32
	owner string
}

func (v Vec) Owner() string { return v.owner }

type Player struct {
	Position Vec
	Name     string
}

type Roster map[int]Player

func Join(name string) Player {
	return Player{Position: Vec{X: 10, Y: 4, owner: "server"}, Name: name}
}

func Delta(n int32) int32 { return n * 2 }

// This import forms a cycle. The Kotlin function also needs world.Roster and world.Delta.
func Tick(players Roster, amount int) int {
	return rules.Step(players, amount)
}
