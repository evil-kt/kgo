private val events = mutableListOf<String>()

private fun stream(label: String, count: Int) = Sequence {
    events.add("open $label")
    object : Iterator<Int> {
        var index = 0
        override fun next(): Int {
            events.add("read $label$index")
            return ++index
        }
        override fun hasNext() = index < count
    }
}

private fun dump() {
    println(events)
    events.clear()
}

private fun checkTiming(s: Sequence<Int>) {
    val it = s.iterator()
    dump()
    println(it.hasNext() && it.hasNext())
    dump()
    println(it.next())
    dump()
    println(it.hasNext())
    dump()
}

fun main() {
    val source = stream("a", 3).map { events.add("map $it"); it }
    val extra = stream("b", 1)
    checkTiming(source + extra)
    checkTiming(source + 4)
    checkTiming(source.dropWhile { it == 1 })
    checkTiming(source.ifEmpty { extra })
    checkTiming(stream("z", 0).ifEmpty { extra })
    checkTiming(sequence { yieldAll(source) })
    checkTiming(sequence { yieldAll(source.iterator()) })
    checkTiming(sequence { yieldAll(source.asIterable()) })
    val iterator = source.iterator()
    println(iterator.asSequence().any())
    dump()
    println(iterator.next())
    dump()

    val broken = object : Iterator<Int> {
        override fun hasNext(): Boolean = error("failed opening")
        override fun next(): Int = 1
    }
    println(sequence<Int> {
        try { yieldAll(broken) } catch (e: IllegalStateException) {
            events.add(e.message ?: "?")
            yield(7)
        }
    }.firstOrNull())
    dump()

    val cursor: Any = source.map { it * 3 }.iterator()
    println(cursor is Iterator<*>)
    val erased = cursor as Iterator<*>
    println(erased.hasNext())
    dump()
    println(erased.next())
    dump()
    val owned = source.iterator()
    println(owned.asSequence().zip(emptySequence<Int>()).toList())
    dump()
    println(owned.next())
    dump()
}
