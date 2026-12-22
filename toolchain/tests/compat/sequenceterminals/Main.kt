private fun message(run: () -> Unit) {
    try {
        run()
        println("ok")
    } catch (e: Throwable) {
        println(e.message)
    }
}

private class Key(val n: Int, val log: MutableList<String>) : Comparable<Key> {
    override fun compareTo(other: Key): Int {
        log.add("compare $n and ${other.n}")
        return n.compareTo(other.n)
    }
}

fun main() {
    var starts = 0
    val source = sequence {
        starts++
        yield(1)
        yield(2)
        yield(3)
    }
    println(source.elementAtOrNull(-1))
    message { source.elementAt(-2) }
    println(source.elementAtOrElse(-3) { it })
    println(starts)
    println(source.last())
    println(source.lastOrNull())
    println(starts)
    val empty = emptySequence<Int>()
    message { empty.single() }
    message { empty.single { true } }
    message { empty.last { true } }
    message { println(empty.firstNotNullOf { it }) }
    message { empty.reduceIndexed { _, a, b -> a + b } }
    message { source.single { it > 0 } }
    message { source.single() }
    val steps = mutableListOf<String>()
    println(source.onEach { steps.add("read $it") }.reduce { a, b ->
        steps.add("sum $a and $b")
        a + b
    })
    println(steps)
    steps.clear()
    val keys = source.map {
        steps.add("read $it")
        Key(it, steps)
    }
    println(keys.max().n)
    println(steps)
    steps.clear()
    println(keys.minOrNull()?.n)
    println(steps)
    var count = 0
    val short = source.onEach { count++ }
    message { short.reduce { _, _ -> error("stopped") } }
    println(count)
    println(sequenceOf<Int?>(3, null).last())
    println(sequenceOf<Int?>(null).lastOrNull())
}
