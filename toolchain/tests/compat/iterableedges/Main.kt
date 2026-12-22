private class Indexed(private val n: Int) : AbstractList<Int>() {
    var opened = 0
    override val size: Int get() = n
    override fun get(index: Int) = 10 + index
    override fun iterator(): Iterator<Int> {
        opened++
        return (0 until n).map { get(it) }.iterator()
    }
}

private fun message(run: () -> Unit) {
    try {
        run()
        println("ok")
    } catch (e: Throwable) {
        println(e.message)
    }
}

private fun inspect(source: Iterable<Int>) {
    println(listOf(source.firstOrNull(), source.lastOrNull(), source.singleOrNull()))
    println(source.elementAtOrNull(0))
    println(source.elementAtOrElse(2) { -it })
    if (source.any()) {
        println(source.first())
        println(source.last())
        println(source.elementAt(0))
    }
    message { source.single() }
}

fun main() {
    val indexed = Indexed(3)
    inspect(indexed)
    println(indexed.opened)
    inspect(listOf(4))
    inspect(listOf())
    inspect(linkedSetOf(1, 2))
    val none: Iterable<Int> = emptySet()
    message { none.last() }
    message { none.last { it > 0 } }
    message { none.elementAt(-1) }
    message { none.single() }
    message { none.single { true } }
    message { println(none.firstNotNullOf { it }) }
    message { none.take(-2) }
    message { none.drop(-3) }
    message { none.reduce { a, b -> a + b } }
    val duplicate: Iterable<Int> = linkedSetOf(2, 4, 6)
    message { duplicate.single { it > 0 } }
    message { duplicate.single() }
    val nullable: Iterable<Int?> = listOf(null, 3)
    println(nullable.first())
    println(nullable.last())
    println(nullable.singleOrNull())
}
