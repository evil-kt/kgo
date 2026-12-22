import kotlinx.coroutines.*

private fun status(block: () -> Unit) {
    try { block(); println("continued") }
    catch (_: ConcurrentModificationException) { println("changed") }
}

private class Counted(private val data: List<Int>) : AbstractList<Int>() {
    var reads = 0
    override val size get() = data.size
    override fun get(index: Int): Int { reads++; return data[index] }
}

fun main() {
    val data = arrayListOf(1, 2, 3)
    val cursor = data.iterator()
    data.addAll(emptyList())
    status { cursor.next() }
    val trim = data.iterator()
    data.trimToSize()
    status { trim.next() }
    val sub = data.subList(0, 2)
    status { for (v in sub) data.remove(v) }

    val live = mutableListOf(4,5,6)
    runBlocking {
        for ((i,value) in live.withIndex()) {
            println("$i/$value")
            if (i == 0) live[1] = 12
            yield()
        }
        try {
            for (element in live) {
                if (element == 4) live.add(7)
                yield()
            }
        } catch (_: ConcurrentModificationException) { println("changed after yield") }

        val source = Counted(listOf(7, 8, 9))
        val view: List<Int> = source
        for (v in view) {
            println(v)
            yield()
            break
        }
        println(source.reads)
    }
}
