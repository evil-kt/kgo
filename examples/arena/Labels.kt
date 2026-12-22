package main

import go.strings.toUpper
import go.strconv.itoa

fun label(name: String, x: Int): String = toUpper(name) + "@" + itoa(x)
