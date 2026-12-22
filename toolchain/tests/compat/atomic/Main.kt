@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
import kotlin.concurrent.atomics.*
import kotlinx.coroutines.*

fun main() = runBlocking {
    val v=AtomicInt(40)
    println(v.incrementAndFetch())
    println(v.fetchAndAdd(3))
    println(v.compareAndExchange(44, -2))
    println(v.updateAndFetch { it * 3 })
    println(AtomicInt(Int.MAX_VALUE).incrementAndFetch())
    val b = AtomicBoolean(false)
    println(b.compareAndSet(false,true))
    println(b.load())
    val ref=AtomicReference<String?>(null)
    println(ref.exchange("kotlin"))
    println(ref.load())
    val a=AtomicIntArray(4) { it*2 }
    println(a.addAndFetchAt(2, 7))
    val lg=AtomicLong(0L)
    coroutineScope {
        repeat(16) { launch(Dispatchers.Default) { repeat(250) { lg.incrementAndFetch() } } }
    }
    println(lg.load())
}
