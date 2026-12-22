@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.selects.*

fun main() = runBlocking {
    val a = Channel<Int>(1)
    val b = Channel<Int>(1)
    a.send(1)
    b.send(2)
    println(select<Int> {
        a.onReceive { yield(); it + 100 }
        b.onReceive { it + 200 }
        onTimeout(0) { -1 }
    })
    println(b.receive())
    val c = Channel<String>()
    val read = async {
        select<String> {
            c.onReceive { yield(); "got $it" }
            onTimeout(5000) { "timeout" }
        }
    }
    yield()
    val sent = select<String> {
        c.onSend("x") { channel -> if(channel === c) "sent" else "wrong" }
        onTimeout(5000) { "timeout" }
    }
    println(sent)
    println(read.await())
    println(select<Int> { a.onReceive { it }; onTimeout(1) { 3 } })
    println(a.trySend(4).isSuccess)
    println(a.receive())
    c.close()
    println(select<String> { c.onReceiveCatching { result -> if(result.isClosed) "closed" else "open" } })
    try {
        select<Int> { c.onReceive { 9 } }
    } catch (e: ClosedReceiveChannelException) { println("eof") }
    val started = CompletableDeferred<Unit>()
    val job = launch { started.complete(Unit) }
    println(select<Int> { started.onAwait { 42 } })
    select<Unit> { job.onJoin { println("joined") } }
    val d = async(start = CoroutineStart.LAZY) { delay(1); 7 }
    println(selectUnbiased<Int> { d.onAwait { yield(); it * it } })
    val loser = launch { select<Unit> { a.onReceive { println("unexpected") } } }
    yield()
    loser.cancelAndJoin()
    a.send(6)
    println(a.receive())
    println(coroutineContext.job.children.count())
}
