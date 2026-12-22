package library

import worker.Step

class Box<T>(val value: T)
fun <T> keep(value: T): T = value
fun runStep(value: Int): Int = Step(value) + 1
