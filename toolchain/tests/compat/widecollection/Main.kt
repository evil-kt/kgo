private fun <T> test(input: Collection<T>) {
    val missing: List<Any?> = listOf(null, 42)
    println(input.containsAll(missing))
    println(input.containsAll(listOf(input.firstOrNull())))
    println(input.containsAll(input))
}
private class Reader {
    fun <T> Iterable<T>.gather(target: MutableCollection<T>) {
        for (e in this) target.add(e)
    }
    fun numbers(): List<Int> {
        val values = mutableListOf<Int>()
        listOf(1,2,3).gather(values)
        return values
    }
}
fun main() {
    test(listOf(1, 2))
    test(listOf("a", "b"))
    test(listOf(42, null))
    test(emptyList<Int>())
    val x: Sequence<Int>? = null
    println(x.orEmpty() === emptySequence<Int>())
    val y: Sequence<Int>? = sequenceOf(1)
    println(y.orEmpty() === y)
    println(y.orEmpty() === sequenceOf(1))
    println(Reader().numbers())
}
