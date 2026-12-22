private val log = mutableListOf<String>()

private fun origin(tag: String, limit: Int = 3) = Sequence {
    log.add("open $tag")
    object : Iterator<Int> {
        var n = 0
        override fun hasNext() = n < limit
        override fun next(): Int {
            log.add("read $tag$n")
            return ++n
        }
    }
}

private fun show() {
    println(log)
    log.clear()
}

fun main() {
    val input = origin("a").onEach { log.add("seen $it") }.map { log.add("map $it"); it * 2 }
    println(input.any())
    show()
    println(input.none())
    show()
    val it = input.iterator()
    show()
    println(it.hasNext() && it.hasNext())
    show()
    println(it.next())
    show()
    val indexed = input.drop(1).mapIndexed { i, n -> i + n }.take(1).onEachIndexed { i, n ->
        log.add("item $i $n")
    }.iterator()
    show()
    println(indexed.hasNext())
    show()
    println(indexed.next())
    println(indexed.hasNext())
    show()
    println(input.filter { it == 4 }.any())
    show()
    println(input.zip(origin("empty", 0)).toList())
    show()
    val zipped = input.zip(origin("z", 1)) { a, b -> log.add("zip"); a + b }.iterator()
    println(zipped.hasNext())
    show()
    println(zipped.next())
    println(zipped.hasNext())
    show()
    val flat = origin("outer").flatMap { origin("inner", it) }.iterator()
    println(flat.hasNext())
    show()
    println(flat.next())
    show()
    val withIndex = input.withIndex().iterator()
    println(withIndex.hasNext())
    show()
    println(withIndex.next())
    show()
    val safe = sequenceOf(4, 5).map<Int, Int> { error("read $it") }
    println(runCatching { safe.any() }.getOrDefault(false))
    println(runCatching { safe.drop(1).any() }.isFailure)
    println(runCatching { safe.take(1).none() }.getOrDefault(true))
}
