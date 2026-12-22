package main

import world.Roster
import world.Tick

class Match(private val players: Roster) {
    fun advance(amount: Int): Int = Tick(players, limit(amount))
}
