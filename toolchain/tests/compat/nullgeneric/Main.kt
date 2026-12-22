import kotlinx.coroutines.*

private fun <T : Any> fill(items: MutableList<T?>, fallback: T): List<T> {
    for (i in items.indices) if (items[i] == null) items[i] = fallback
    return items.requireNoNulls()
}

private fun <T : Any> firstAt(items: List<T?>, default: T, index: Int = 0): T {
    if (index >= items.size) return default
    return items[index] ?: firstAt(items, default, index + 1)
}

private suspend fun <T : Any> scan(items: List<T?>, fallback: T): T {
    yield()
    return firstAt(items, fallback)
}

private fun <T : Any, R> visit(items: List<T?>, mapping: (T) -> R): List<R> =
    items.filterNotNull().map(mapping)

private class Cell(val n: Int)

fun main() = runBlocking<Unit> {
    val xs = mutableListOf<Int?>(null, null, 2)
    println(firstAt(xs, 42))
    println(firstAt(xs, 99, 3))
    println(scan(xs, 8))
    println(fill(xs, 6))
    println(xs)
    println(firstAt(listOf(null, "hi"), "bye"))
    println(firstAt(emptyList<Long?>(), 1234L))
    println(visit(listOf(1, null, 2, null)) { it.toString() + "!" })
    val cells = listOf(null, Cell(10))
    println(firstAt(cells, Cell(0)).n)
    println(scan(cells, Cell(4)).n)
}
