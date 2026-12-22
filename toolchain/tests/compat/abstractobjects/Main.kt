private fun observe(source: AbstractMap<String, Int>) {
    println(source.equals(mapOf("one" to 1)))
    println(source.hashCode() == mapOf("one" to 1).hashCode())
    println(source.toString())
}

private fun observeSet(source: AbstractSet<Int>) {
    println(source.equals(setOf(1, 2)))
    println(source.hashCode() == setOf(1, 2).hashCode())
    println(source.toString())
}

private class View(private val source: Map<String, Int>) : AbstractMap<String, Int>() {
    override val entries: Set<Map.Entry<String, Int>> get() = source.entries
}

private class Table : AbstractMutableMap<String, Int>() {
    private val source = linkedMapOf<String, Int>()
    var writes = 0
    override val entries: MutableSet<MutableMap.MutableEntry<String, Int>>
        get() = source.entries
    override fun put(key: String, value: Int): Int? {
        writes++
        return source.put(key, value)
    }
}
private class PairSet : AbstractSet<Int>() {
    override val size: Int get() = 2
    override fun iterator(): Iterator<Int> = listOf(1, 2).iterator()
}

private fun change(base: AbstractMutableMap<String, Int>) {
    println(base.put("one", 1))
    observe(View(base))
    println(base.put("one", 2))
    println(base["one"])
}

fun main() {
    val table = Table()
    change(table)
    println(table.writes)
    observeSet(PairSet())
}
