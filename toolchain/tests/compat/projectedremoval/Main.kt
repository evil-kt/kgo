@file:OptIn(ExperimentalStdlibApi::class)
fun main() {
    val source = mutableMapOf("a" to 1, "b" to 2, "c" to 3)
    val detached = source.entries.map { it.copy() }
    val item = detached[1] as Map.Entry<*, *>
    println(source.entries.remove(item))
    println(source)
    println(source.entries.remove(null as Any?))
    println(source.entries.remove("x" as Any?))
    println(source.entries.removeAll(detached))
    println(source.isEmpty())

    val ints = mutableListOf(1, 2, 3, 4)
    val view: MutableCollection<out Number> = ints
    println(view.remove(1L as Number))
    println(view.remove(2 as Number))
    println(view.retainAll(listOf<Number>(1, 4, 10.0)))
    println(ints)
    val values = mutableSetOf<String?>(null, "a", "b")
    val projected: MutableCollection<out Any?> = values
    println(projected.remove(null as Any?))
    println(projected.removeAll(listOf<Any?>("b", 123)))
    println(values)

    val prices = mutableMapOf("small" to 1, "large" to 2)
    for (entry in prices) entry.setValue(entry.value * 2)
    val readOnly: Map<String, Int> = prices
    for (entry in readOnly) println(entry.key + "=" + entry.value)
    println(prices)
}
