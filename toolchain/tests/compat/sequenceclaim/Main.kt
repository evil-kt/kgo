private fun claimed(s: Sequence<*>): Boolean = try {
    s.iterator()
    false
} catch (e: IllegalStateException) {
    true
}

fun main() {
    var opened = 0
    var read = 0
    val source = Sequence {
        opened++
        listOf(1, 2, 3).iterator()
    }
    val once = source.constrainOnce()
    println(once.constrainOnce() === once)
    val chain = once.map { read++; it * 2 }.filter { it > 2 }.take(1)
    println("$opened/$read")
    val cursor = chain.iterator()
    println("$opened/$read")
    println(claimed(once))
    println(claimed(chain))
    println(cursor.next())
    println(cursor.hasNext())
    println("$opened/$read")

    val next = generateSequence { if (read < 5) ++read else null }
    val it = next.asIterable().iterator()
    println(claimed(next))
    println(read)
    println(it.next())
    println(read)
    val owned = listOf(9, 8, 7).iterator()
    val wrapped = owned.asSequence()
    println(wrapped.iterator() === owned)
    println(claimed(wrapped))

    val nested = sequenceOf(1, 2).map { sequenceOf(it, -it) }
    println(nested.flatten().toList())
    println(source.flatMap { sequenceOf(it, it + 1) }.take(3).toList())
    println(emptySequence<Int>().ifEmpty { source }.toList())
    println(source.drop(0) === source)
    val zero = source.constrainOnce()
    println(zero.take(0).toList())
    println(zero.first())
    val widened: Sequence<Any> = source
    println(widened === source)
    println(widened.take(2).toList())
    val a = source.constrainOnce()
    val b = source.constrainOnce()
    val zipped = (a zip b).iterator()
    println(claimed(a))
    println(claimed(b))
    println(zipped.next())
}
