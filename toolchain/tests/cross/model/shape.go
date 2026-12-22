package model

type Vec struct {
	X, Y  int32
	owner string
}
type Player struct {
	Position Vec
	Level    int
}
type Roster map[int]Player

func Seed() Player          { return Player{Vec{4, 6, "origin"}, 9} }
func (v Vec) Owner() string { return v.owner }
