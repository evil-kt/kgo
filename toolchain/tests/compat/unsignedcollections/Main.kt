@file:OptIn(ExperimentalUnsignedTypes::class)

private fun <T> describe(input: Collection<T>) {
    println(input.size)
    println(input.isEmpty())
    println(input.containsAll(input.take(1)))
    println(input.joinToString())
}
private fun <T> each(input: Iterable<T>) {
    println(input.toList())
}

fun main() {
    val a = uintArrayOf(2u, 4u, UInt.MAX_VALUE)
    val numbers: Collection<UInt> = a
    val stream: Iterable<UInt> = a
    a[0] = 5u
    println(numbers.first())
    println(stream.first())
    describe(a)
    describe(ubyteArrayOf(1u, 255u))
    describe(ushortArrayOf(65535u, 0u))
    describe(ulongArrayOf())
    each(a)
    each(ulongArrayOf(ULong.MAX_VALUE))
    println(5u in a)
    println(a.containsAll(listOf(4u, 5u)))
    println(a.containsAll(listOf(4u, 8u)))
    val dest = mutableListOf<UInt>()
    dest.addAll(a)
    println(dest)
    println(dest.containsAll(a))
    dest.removeAll(uintArrayOf(4u))
    println(dest)
    println(a.toList())
}
