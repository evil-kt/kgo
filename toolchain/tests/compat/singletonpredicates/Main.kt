@file:OptIn(ExperimentalStdlibApi::class)
fun main() {
    val nan = Double.fromBits(0x7ff8000000000011L)
    println(doubleArrayOf(nan, Double.NaN).allEqual())
    println(doubleArrayOf(0.0, -0.0).allEqual())
    println(floatArrayOf(1f, 2f).allEqualBy { Float.NaN })
    println(sequenceOf(1, 2).allEqualBy { -0.0 * (it - 2) })
    println(sequenceOf(Double.NaN, 1.0).isSorted())
    println(listOf(0.0, -0.0).isSorted())
    var count = 0
    println(sequenceOf(1).allDistinctBy { count++; it })
    println(intArrayOf(1).allDistinctBy { count++; it })
    println(listOf(1).allEqualBy { count++; it })
    println(sequenceOf(1).isSortedBy { count++; it })
    println(count)
    val failed = sequence {
        yield(42)
        throw IllegalArgumentException("first failure")
    }.iterator()
    println(failed.next())
    println(runCatching { failed.hasNext() }.exceptionOrNull()?.message)
    println(runCatching { failed.next() }.exceptionOrNull() is IllegalStateException)
}
