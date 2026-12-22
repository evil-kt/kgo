@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlin.coroutines.*

fun main() = runBlocking {
    val pool = newSingleThreadContext("ordered")
    val started = CompletableDeferred<Unit>()
    val parked = CompletableDeferred<Unit>()
    var cleaned = false
    val worker = launch(pool) {
        try {
            started.complete(Unit)
            parked.await()
            println("unexpected dispatch")
        } finally {
            cleaned = true
        }
    }
    started.await()
    // Use the same FIFO queue as a barrier.
    withContext(pool) { println(currentCoroutineContext()[ContinuationInterceptor] === pool) }
    pool.close()
    parked.complete(Unit)
    worker.join()
    println(worker.isCancelled)
    println(cleaned)
    val late = async(pool) { 42 }
    late.join()
    println(late.isCancelled)
    println(isActive)
    val pair = newFixedThreadPoolContext(2, "pool")
    try {
        val children = (1..30).map { n -> async(pair) { yield(); n } }
        println(children.awaitAll().sum())
    } finally {
        pair.close()
    }
}
