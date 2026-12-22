private class Entries : Iterable<Int> {
    override fun iterator(): Iterator<Int> = listOf(8, 9).iterator()
}

private fun read(it: Iterator<*>) = it.next()

private fun probe(items: MutableList<String>?) {
    println(items?.sumOf { it.length })
    println(items?.count { it.startsWith("x") })
    println(items?.map { it.uppercase() })
    println(items?.joinToString("/"))
    println(items?.distinct())
    println(items?.asSequence()?.take(1)?.none())
    println(items?.toSet())
}

private fun size(source: Iterable<*>?): Int? {
    if (source is Collection<*>) return source.size
    return null
}

fun main() {
    val groups = hashMapOf("a" to mutableListOf("x", "yz", "x"))
    probe(groups["a"])
    probe(groups["b"])
    println(groups["a"]?.sumOf { it.length })
    println(groups["b"]?.sumOf { it.length })
    println(size(groups["a"]))
    println(size(groups["b"]))
    println(size(listOf(1, 2)))
    println(size((1..3).asSequence().asIterable()))
    val entries = Entries()
    println(size(entries))
    val wide: Iterable<*> = entries
    println(wide === entries)
    println(read(entries.iterator()))
    println(wide.toList())
    val items: MutableSet<String>? = mutableSetOf("box", "hi")
    println(items?.sumOf { it.length })
}
