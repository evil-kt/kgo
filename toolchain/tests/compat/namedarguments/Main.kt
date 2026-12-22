@file:OptIn(ExperimentalUnsignedTypes::class, kotlin.uuid.ExperimentalUuidApi::class)

import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

fun main() {
    println(6.downTo(to = 3).toList())
    println(1L.until(to = 4).toList())
    println(abs(n = -5))
    println(abs(n = -42L))
    println(1.seconds.times(scale = 3))
    println(9.seconds.div(scale = 1.5))
    println(Uuid.fromUByteArray(ubyteArray = UByteArray(16)))
    val order = compareBy<String> { it.length }.then(comparator = naturalOrder<String>())
    val data = arrayOf("keep", "bb", "y", "x", "a")
    data.sortWith(comparator = order, fromIndex = 1)
    println(data.joinToString())
    data.sortWith(comparator = naturalOrder<String>(), toIndex = 3)
    println(data.joinToString())
    val format = HexFormat {
        bytes(builderAction = { byteSeparator = "-" })
        number(builderAction = { prefix = "#" })
    }
    println(byteArrayOf(1, 23).toHexString(format))
    println(42.toHexString(format))
    val dest = mutableListOf<Int>()
    listOf(1, null).filterNotNullTo<MutableList<Int>, Int>(dest)
    arrayOf(null, 2).filterNotNullTo<MutableList<Int>, Int>(dest)
    sequenceOf(3, null).filterNotNullTo<MutableList<Int>, Int>(dest)
    println(dest)
}
