private fun arrays(source: Array<out Int>) {
    println(source.isEmpty<Int>())
    println(source.isNotEmpty<Int>())
    println(source.first<Int>())
    println(source.lastOrNull<Int>())
    println(source.groupBy<Int, Int, String>({ it % 2 }, { it.toString() }))
    println(source.distinctBy<Int, Int> { it % 2 })
    println(source.toList<Int>())
    println(source.withIndex<Int>().map { it.index to it.value })
    println(source.fold<Int, Int>(1) { x, y -> x * y })
    println(source.sum())
    val alias = source.onEach<Int> { check(it > 0) }
    println(alias === source)
    source.sort<Int>()
    println(alias.contentToString())
}

private fun read(input: Map<out CharSequence, Int>) {
    println(input.isNotEmpty<CharSequence, Int>())
    println(input.map<CharSequence, Int, Int> { it.key.length + it.value })
    println(input.asSequence<CharSequence, Int>().map { it.value }.toList())
    input.forEach<CharSequence, Int> { println(it.key) }
    println(input.maxOf<CharSequence, Int, Int> { it.value })
}

private fun write(output: MutableMap<in String, in Int>) {
    output.putAll<String, Int>(listOf("a" to 1, "b" to 2))
    output.plusAssign<String, Int>("c" to 3)
    output.plusAssign<String, Int>(sequenceOf("d" to 4))
    output.putAll<String, Int>(arrayOf("e" to 5))
}

private fun mutate(values: MutableCollection<in Int>) {
    values.plusAssign<Int>(1)
    values.plusAssign<Int>(listOf(2, 3, 4, 5))
    println(values.addAll<Int>(arrayOf(6, 7)))
    println(values.removeAll<Int>(sequenceOf(1, 3, 7)))
    println(values.retainAll<Int>(arrayOf(2, 4, 6)))
    values.minusAssign<Int>(4)
}

fun main() {
    arrays(arrayOf(4, 1, 3, 2))
    read(linkedMapOf("long" to 2, "a" to 9))
    val output = mutableMapOf<Any, Number>()
    write(output)
    println(output)
    val values = mutableListOf<Any?>("seed", null)
    mutate(values)
    println(values)
}
