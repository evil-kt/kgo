// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

// Kotlin Int constants, shifts and limits, with a separate Long control.
const val MAXI = Int.MAX_VALUE
const val MINI = Int.MIN_VALUE
const val NEXT = MAXI - 1
const val BITS = Int.SIZE_BITS
const val ALL = -1 ushr 1
const val BIGL: Long = 3_000_000_000 * 4
const val GREETING = "max=$MAXI"

fun main() {
    println(MAXI)
    println(MINI)
    println(NEXT)
    println(BITS)
    println(ALL == Int.MAX_VALUE)
    println(BIGL)
    println(GREETING)
    val c = 3_000_000_000
    println(c)
    println(c + 1)
    println(Long.MAX_VALUE)
    println(Long.MIN_VALUE)
    println(Long.MAX_VALUE + 1)
    println(Int.MIN_VALUE - 1)
    println(Byte.MAX_VALUE)
    println(Short.MIN_VALUE)
    println(Char.MAX_VALUE.code)
    println('A'.code)
    println(Int.MAX_VALUE / 2 + 1)
    println(Int.MAX_VALUE * 2)
    println(-Int.MAX_VALUE)
}
