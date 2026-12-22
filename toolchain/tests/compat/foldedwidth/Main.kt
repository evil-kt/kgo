private const val WRAPPED = Int.MAX_VALUE + 1
private const val SHIFTED = 1 shl 64

fun main() {
    println(listOf(WRAPPED, 1 shl 40, SHIFTED, -1 ushr 1))
    println(listOf((Int.MAX_VALUE + 1).toLong(), Long.MAX_VALUE + (Int.MAX_VALUE + 1)))
    println(listOf((UInt.MAX_VALUE + 1u).toULong(), ULong.MAX_VALUE + 1uL))
    println(listOf(1L shl 64, -1L ushr 64, 1L shl -1, 1uL shl 64))
    var count = 0
    for (i in (Int.MAX_VALUE + 1)..(Int.MIN_VALUE + 1)) {
        check(++count <= 2)
        println(i)
    }
    println(count)
}
