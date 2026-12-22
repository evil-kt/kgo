private fun <I : Iterator<*>> firstOf(it: I): Any? = if (it.hasNext()) it.next() else null
private fun <T : Throwable> causeOf(err: T): String? = err.cause?.message

fun main() {
    println(firstOf(listOf(42).iterator()))
    println(firstOf(sequenceOf("sequence").iterator()))
    println(firstOf(listOf<String>().iterator()))
    println(causeOf(IllegalStateException("outer", IllegalArgumentException("inner"))))

    val map = mutableMapOf("a" to 1, "b" to 2)
    val keys = map.keys.iterator()
    println(keys.next())
    map["c"] = 3
    try { println(keys.next()) } catch (_: ConcurrentModificationException) { println("modified") }

    val finish = buildMap {
        put("x",1)
        put("y",2)
        put("z",3)
        val iter = entries.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            if (item.value % 2 != 0) iter.remove()
        }
    }
    println(finish)
    val set = mutableSetOf(1,2,3,4)
    set.removeAll { it % 2 == 0 }
    println(set)
}
