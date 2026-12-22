@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.AtomicArray
import kotlin.concurrent.atomics.AtomicLongArray
import kotlin.concurrent.atomics.update
import kotlin.concurrent.atomics.updateAndFetch
import kotlin.concurrent.atomics.fetchAndUpdate
import kotlin.concurrent.atomics.updateAt
import kotlin.concurrent.atomics.fetchAndUpdateAt
import kotlin.concurrent.atomics.updateAndFetchAt
import kotlin.concurrent.atomics.plusAssign
import kotlin.concurrent.atomics.minusAssign
import kotlin.concurrent.atomics.fetchAndIncrementAt
import kotlin.concurrent.atomics.decrementAndFetchAt
import kotlinx.coroutines.*

private fun leave(cell: AtomicInt): Int {
    cell.update { count ->
        if (count > 1) return count * 2
        99
    }
    return -1
}

fun main() = runBlocking {
    val cell = AtomicInt(2)
    println(leave(cell))
    println(cell.load())
    cell += 3
    cell -= 1
    println(cell.fetchAndUpdate { it * 2 })
    println(cell.load())
    var attempts = 0
    println(cell.updateAndFetch {
        if (attempts++ == 0) cell.store(20)
        it + 1
    })
    println(attempts)
    val reference = AtomicReference<String?>(null)
    reference.update<String?> { it ?: "a" }
    println(reference.updateAndFetch<String?> { it + "b" })
    println(reference.fetchAndUpdate<String?> { null })
    println(reference.load())
    val array = AtomicArray(arrayOf("a", "b"))
    array.updateAt<String>(0) { it + it }
    println(array.fetchAndUpdateAt<String>(0) { it + "!" })
    println(array.updateAndFetchAt<String>(0) { it + "?" })
    val count = AtomicLongArray(1)
    println(count.fetchAndIncrementAt(0))
    println(count.decrementAndFetchAt(0))
    coroutineScope {
        repeat(8) {
            launch(Dispatchers.Default) { repeat(500) { count.updateAt(0) { it + 1L } } }
        }
    }
    println(count.loadAt(0))
}
