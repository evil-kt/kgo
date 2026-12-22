import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private inline fun readBack(source: Int): Int {
    var total = 0
    val update: (Int) -> Unit = { value -> total += value }
    update(source)
    update(source + 1)
    return total
}

private inline fun gather(source: Int): List<Int> {
    val output = mutableListOf<Int>()
    val add: (Int) -> Unit = { value -> output.add(value) }
    add(source)
    return output
}

private fun regular() {
    val value = readBack(7)
    println(value)
}

private fun collection() {
    val value = gather(8)
    println(value)
}

private suspend fun firstSample(flow: Flow<Int?>) {
    val value = flow.firstOrNull()
    println(value)
}

private suspend fun singleSample(flow: Flow<Int>) {
    val value = flow.singleOrNull()
    println(value)
}

fun main() = runBlocking {
    regular()
    collection()
    singleSample(emptyFlow())
    singleSample(flowOf(12))
    singleSample(flowOf(12, 24))
    firstSample(flowOf(13, null))
    firstSample(flowOf(null, 13))
    val value = combine(emptyList()) { items: Array<Int> -> items.sum() }.singleOrNull()
    println(value)
}
