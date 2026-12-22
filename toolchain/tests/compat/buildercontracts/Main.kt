@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.selects.*
import kotlinx.coroutines.sync.*

fun main() = runBlocking {
    val a: Int
    coroutineScope { yield(); a = 42 }
    val b: Int
    supervisorScope { b = 21 }
    val c: String
    withContext(Dispatchers.Default) { yield(); c = "ok" }
    val d: Int
    withTimeout(10_000L) { d = a + b }
    val e: Int
    select<Unit> {
        e = 29
        Job().apply { complete() }.onJoin {}
    }
    val f: String
    Channel<Int>().consume { f = c + "!" }
    val g: Int
    Mutex().withLock { g = e + 1 }
    val h: Int
    Semaphore(1).withPermit { h = d + 1 }
    println(listOf(a, b, c, d, e, f, g, h))
}
