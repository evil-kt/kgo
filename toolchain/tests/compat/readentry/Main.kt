@file:OptIn(ExperimentalStdlibApi::class)

private class Counter(private var number: Int) : Map.Entry<String, Int> {
    var keys = 0
    var reads = 0
    override val key: String get() { keys++; return "n" }
    override val value: Int get() { reads++; return number }
    fun increase() { number++ }
}

private class State(private val source: Map.Entry<String, Int>) : AbstractMap<String, Int>() {
    override val entries: Set<Map.Entry<String, Int>>
        get() = setOf(source)
}

private class Single : Map<String, Int?> {
    override val entries: Set<Map.Entry<String, Int?>>
        get() = setOf(object : Map.Entry<String, Int?> {
            override val key: String get() = "n"
            override val value: Int? get() = null
        })
    override val keys = setOf("n")
    override val values = listOf<Int?>(null)
    override val size = 1
    override fun isEmpty() = false
    override fun containsKey(key: String) = key == "n"
    override fun containsValue(value: Int?) = value == null
    override operator fun get(key: String): Int? = null
}

private fun inspect(value: Any?) {
    println(value is Map.Entry<*, *>)
    println(value is Map.Entry<*, *>?)
    println((value as? Map.Entry<*, *>)?.value)
    if (value is Map.Entry<*, *>) println(value.key)
}

private fun observe(view: Map.Entry<String, Int>, change: () -> Unit) {
    val projected: Map.Entry<Any, Number> = view
    println(projected === view)
    println(projected.key)
    change()
    println(projected.value.toInt())
    println(view.value)
}

fun main() {
    val live = Counter(8)
    val entry: Map.Entry<String, Int> = live
    val projected: Map.Entry<*, *> = entry
    println(projected.key)
    println(live.keys)
    println(live.reads)
    live.increase()
    println(projected.value)
    println(live.reads)
    observe(live) { live.increase() }
    println(projected === live)
    inspect(live)
    inspect(123)
    inspect(null)
    val map = State(live)
    println(map["n"])
    live.increase()
    println(map.entries.first().value)
    println(map["n"])
    val maybe: Map<String,Int?> = Single()
    println(maybe.getOrDefault("n", 9))
    println(maybe.getOrDefault("missing", 7))
    val copy = mutableMapOf<String,Int?>()
    copy.putAll(maybe)
    println(copy.entries.first().toPair())
    val m = mutableMapOf("a" to 17)
    val read: Map<String,Int> = m
    val first = read.entries.first()
    m["a"] = 90
    println(first.value)
    val writable = m.entries.first()
    observe(writable) { writable.setValue(67) }
    println(m["a"])
    val detached = writable.copy()
    val again = detached.copy()
    println(detached === again)
    writable.setValue(99)
    println(detached.value)
    println(writable.value)
    val optional = mutableMapOf<String?, Int?>(null to null, "x" to 8)
    val nullableItems: Collection<Map.Entry<*, *>> = optional.entries
    println(nullableItems.map { it.toPair() })
    println(nullableItems.contains(optional.entries.first().copy()))
    val numbers: Collection<Map.Entry<String?, Number?>> = optional.entries
    val projectedSet: Set<Map.Entry<String?, Number?>> = optional.entries
    println(numbers.map { it.key to it.value?.toLong() })
    println(projectedSet.map { it.key to it.value?.toLong() })
    val (k,v) = first
    println(k + v)
    println(read.asSequence().map { it.toPair() }.toList())
}
