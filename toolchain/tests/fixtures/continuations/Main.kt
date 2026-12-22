import kotlinx.coroutines.*

private suspend fun descend(depth: Int): Int {
    if (depth == 0) {
        yield()
        return threadCount()
    }
    return 1 + descend(depth - 1)
}

private fun mapRoundTrip() {
    val data = mutableMapOf("z" to 2, "a" to 3)
    val returned = editNative(data, data)
    check(data["z"] == 3 && data["x"] == 6 && data.size == 2)
    check("a" !in data)
    returned["x"] = 8
    check(goValue() == 8 && data["x"] == 8)
    check(data.remove("x") == 8 && goValue() == 0)
    println("map-alias-ok")
}

fun main() = runBlocking {
    mapRoundTrip()
    val before = threadCount()
    val gate = CompletableDeferred<Int>()
    var parked = 0
    val tasks = (1..3000).map { i ->
        async {
            parked++
            gate.await() + i
        }
    }
    while (parked != tasks.size) yield()
    val extra = threadCount() - before
    check(extra < 16)
    check(gate.complete(1))
    val results = tasks.awaitAll()
    check(results.size == 3000 && results.first() == 2 && results.last() == 3001)
    check(descend(25000) - 25000 < before + 16)
    println("parked=$parked extra=$extra depth=25000")
}
