package main

import (
	"fmt"

	"arena.local/demo/rules"
	"arena.local/demo/world"
)

// Only the Kotlin class in this package needs the local helper.
func limit(n int) int { return min(n, 3) }

func main() {
	players := world.Roster{1: world.Join("Ada")}
	before := players[1]
	match := NewMatch(players)
	x := match.Advance(5)
	fmt.Printf("%s -> %s, owner=%s\n", Label(before.Name, int(before.Position.X)), Label(players[1].Name, x), rules.OwnerOf(players))
}
