package logic

import model.Player
import model.Vec
import model.Roster

fun move(source: Player): Player {
    var player = source
    player.position.x += 3
    return player
}

fun patch(players: Roster) {
    players[1].position.y++
}

fun vector(): Vec = Vec(11, 12)
