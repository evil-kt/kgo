package main

import go.github.com.google.uuid.newString
import go.strings.toUpper as upper

fun nextId(): String = upper(newString())
