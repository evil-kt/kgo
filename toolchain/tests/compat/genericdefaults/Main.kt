private class Bucket<K, V>(
    val key: K,
    val contents: MutableList<V> = mutableListOf<V>()
) {
    fun append(values: List<V> = emptyList<V>()) { contents.addAll(values) }
}
private fun <T> copy(values: List<T>, into: MutableList<T> = mutableListOf<T>()): List<T> {
    into.addAll(values)
    return into
}
fun main() {
    val bucket = Bucket<String, Int>("items")
    bucket.append()
    bucket.append(listOf(1, 2))
    println(bucket.contents)
    println(copy(listOf("go", "kotlin")))
    println(Bucket<Int, String>(1).contents)
    println(naturalOrder<Int>() === reverseOrder<Int>().reversed())
    println(naturalOrder<String>().reversed() === reverseOrder<String>())
    val erased: Any = naturalOrder<Int>()
    println(erased === naturalOrder<Long>())
}
