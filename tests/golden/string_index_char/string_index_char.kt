// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

// Indices and Char values use UTF-16 code units.
val String.firstChar get() = this[0]

fun kind(s: String): String = when (s[0]) {
    'a' -> "a"
    'é' -> "e-acute"
    else -> "other"
}

fun main() {
    val s = "héllo"
    println(s[0])
    println(s[1])
    println(s[1] == 'é')
    println(s[3] == 'l')
    println(s[0].code)
    println(s[1].code)
    println(s[2].code) // the first 'l'
    println(s.firstChar)
    println(kind("abc"))
    println(kind("éa"))
    println(kind("zz"))
    var vowels = 0
    for (i in 0 until s.length) {
        if (s[i] == 'o') vowels++
    }
    println(vowels)
    try {
        println(s[10])
    } catch (e: IndexOutOfBoundsException) {
        println("caught")
    }
}
