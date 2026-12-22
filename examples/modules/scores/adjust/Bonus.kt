package demo.adjust

import demo.score.floorAtZero

internal fun applyBonus(points: Int, bonus: Int) = floorAtZero(points + bonus)
