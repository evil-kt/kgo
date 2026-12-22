package demo.score

import demo.adjust.applyBonus

fun total(points: Int, bonus: Int): Int = applyBonus(points, bonus)
internal fun floorAtZero(value: Int) = if (value < 0) 0 else value
