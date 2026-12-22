package rules

import world.Delta
import world.Roster

fun step(players: Roster, amount: Int): Int {
    players[1].position.x += Delta(amount)
    return players[1].position.x
}

fun ownerOf(players: Roster): String = players[1].position.owner()
