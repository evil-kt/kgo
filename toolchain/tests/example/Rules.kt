package main

fun greet(name: String): String = wrap(name.uppercase())
fun kotlinStep(n: Int): Int = if (n <= 0) 0 else goStep(n - 1) + 1
