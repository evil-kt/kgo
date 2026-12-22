@file:OptIn(ExperimentalUnsignedTypes::class)

fun main() {
    val ints = intArrayOf(-1, Int.MIN_VALUE, 2)
    val us = ints.asUIntArray()
    println(us[0])
    println(us.contentToString())
    val copy = us.toIntArray()
    us[2] = UInt.MAX_VALUE
    ints[0] = -2
    println(us[0])
    println(ints[2])
    println(ints.toList())
    println(copy.toList())
    println(ints.contentHashCode())
    println(us.contentHashCode())
    for (v in us) println(v)
    val bytes = byteArrayOf(-1,0,42)
    val ub = bytes.asUByteArray()
    ub[2] = 200u
    println(bytes.contentToString())
    println(ub.contentToString())
    println(ub.contentHashCode())
    val longs = ulongArrayOf(ULong.MAX_VALUE,0uL)
    longs.asLongArray()[1] = -2L
    println(longs.toList())
    println(shortArrayOf(-1,0,1).asUShortArray().toList())
    val nullable:IntArray?=null
    println(nullable.contentToString())
    println(nullable.contentHashCode())
    println(nullable contentEquals intArrayOf())
    val nested = arrayOf(intArrayOf(-1,2), intArrayOf(3))
    println(nested.contentDeepEquals(arrayOf(intArrayOf(-1,2), intArrayOf(3))))
    println(nested.contentDeepToString())
    println(nested.contentDeepHashCode())
    println(arrayOf(4,2,1).toIntArray().toList())
    println(arrayOf("ab","x").mapIndexedNotNull { i,v -> if(i==0)v else null })
    println(arrayOf("a","23").firstNotNullOf { it.toIntOrNull() })
    println(arrayOf(arrayOf(1,2),arrayOf(3)).flatten())
    println(arrayOf(1 to "a", 2 to "b").unzip())
}
