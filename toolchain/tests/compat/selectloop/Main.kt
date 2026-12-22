@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.selects.*
import kotlin.time.Duration.Companion.seconds

fun main() = runBlocking {
    val a = Channel<Int>(Channel.UNLIMITED)
    val b = Channel<Int>()
    repeat(5) { a.send(it) }
    a.close()
    var sum = 0
    whileSelect {
        a.onReceiveCatching { r ->
            if(r.isSuccess) sum += r.getOrThrow()
            r.isSuccess
        }
        onTimeout(5.seconds) { false }
    }
    println(sum)
    try {
        select<Int> { b.onReceive { it }; b.onReceive { it+1 } }
    } catch (e: IllegalStateException) { println("duplicate") }
    println(b.trySend(2).isFailure)
    val x = CompletableDeferred<Int>()
    x.completeExceptionally(IllegalStateException("best"))
    try {
        select<Int> { x.onAwait { it }; onTimeout(0) { 1 } }
    } catch(e: IllegalStateException) { println(e.message) }
    val pending = launch { select<Unit> { b.onSend(42) { println("unexpected") } } }
    yield()
    pending.cancelAndJoin()
    println(b.tryReceive().isFailure)
    println(withTimeoutOrNull(2) { select<Int> { } })
}
