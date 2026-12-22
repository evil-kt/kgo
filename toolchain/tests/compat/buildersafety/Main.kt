private fun denied(block: () -> Unit) {
    try { block(); println("changed") }
    catch (_: UnsupportedOperationException) { println("read only") }
}

fun main() {
    val writable: MutableList<Int>
    val view: MutableList<Int>
    val list = buildList {
        writable = this
        add(1); add(2); add(3)
        view = subList(0, 2)
        view[1] = 8
    }
    println(list)
    denied { writable.add(4) }
    denied { view.removeAt(0) }
    denied { writable.addAll(emptyList()) }
    denied { writable.clear() }
    println(list)
    println(buildList<Int> {} === buildList<Int> {})

    val keys: MutableSet<String>
    val values: MutableCollection<Int>
    val first: MutableMap.MutableEntry<String,Int>
    val prices = buildMap<String,Int> {
        put("one",1); put("two",2)
        val stale = entries.first()
        this["three"] = 3
        try { println(stale.value) } catch (_: ConcurrentModificationException) { println("stale") }
        first = entries.first()
        first.setValue(7)
        keys = this.keys
        values = this.values
    }
    println(prices)
    denied { first.setValue(0) }
    denied { keys.remove("missing") }
    denied { values.clear() }
    println(prices)
    println(buildMap<Int, Int> {} === buildMap<Int, Int> {})

    val retained: MutableSet<String>
    println(buildSet<String> { add("ok"); retained = this })
    denied { retained.add("ok") }
    denied { retained.remove("missing") }
    denied { retained.retainAll(emptySet()) }
    println(buildSet<Int> {} === buildSet<Int> {})
}
