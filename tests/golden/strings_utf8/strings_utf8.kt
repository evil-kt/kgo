// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

import kotlin.go.runes
import kotlin.go.runeCount
import kotlin.go.bytes

fun main() {
    // Kotlin indices use UTF-16. The explicit Go views expose code points and UTF-8 bytes.
    val s = "héllo"
    println(s.length)
    println(s.runeCount())
    println(s.runes().size)
    println(s.bytes().size)
    println(s[0])
    println(s[1])
    println(s.substring(0, 1))
    println(s.indexOf('l'))
    println(s.reversed())
    println(s.first())
    println(s.last())
    var count = 0
    for (c in s) {
        count += 1
    }
    println(count)
}
