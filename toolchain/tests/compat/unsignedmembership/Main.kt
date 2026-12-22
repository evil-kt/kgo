@file:OptIn(ExperimentalUnsignedTypes::class)

import kotlin.reflect.*

private fun inspect(item: Any) {
    println(listOf(item is Collection<*>, item is Iterable<*>, item is MutableCollection<*>, item is List<*>))
    println(listOf(Collection::class.isInstance(item), Iterable::class.isInstance(item),
        MutableCollection::class.isInstance(item)))
    val values = Collection::class.safeCast(item)
    val sequence = item as? Iterable<*>
    println(values?.size)
    println(values?.joinToString(","))
    println(sequence?.joinToString(","))
}

fun main() {
    inspect(ubyteArrayOf(1u, 255u))
    inspect(ushortArrayOf(3u, 65535u))
    inspect(uintArrayOf(1u, UInt.MAX_VALUE))
    inspect(ulongArrayOf(1uL, ULong.MAX_VALUE))
    inspect(uintArrayOf())
    inspect(byteArrayOf(1, 2))
    inspect(intArrayOf(3))
    inspect(arrayOf(4u))
    val unsigned = ubyteArrayOf(7u)
    val value: Any = unsigned
    val collection = value as Collection<*>
    println(collection.first())
    unsigned[0] = 9u
    println(collection.first())
}
