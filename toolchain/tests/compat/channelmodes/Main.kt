import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*

fun main() = runBlocking {
    val dropped = mutableListOf<Int>()
    val c = Channel<Int>(Channel.CONFLATED, onUndeliveredElement = { dropped.add(it) })
    repeat(10) { c.send(it) }
    println(c.receive())
    println(dropped)
    c.close()
    println(c.isClosedForReceive)
    println(c.isClosedForSend)
    val unlimited = Channel<Int>(Channel.UNLIMITED)
    repeat(4000) { unlimited.send(it) }
    unlimited.close()
    println(unlimited.toList().sum())
    for (mode in listOf(BufferOverflow.DROP_OLDEST, BufferOverflow.DROP_LATEST)) {
        val discarded = mutableListOf<Int>()
        val q = Channel<Int>(2, mode) { discarded.add(it) }
        q.send(1)
        q.send(2)
        q.send(3)
        println(q.trySend(4).isSuccess)
        q.close()
        println(q.toList())
        println(discarded)
    }
    val failure = IllegalStateException("closed")
    val pipe = Channel<Int>(1)
    pipe.invokeOnClose { println(it?.message) }
    pipe.send(1)
    println(pipe.close(failure))
    println(pipe.close())
    println(pipe.receiveCatching().getOrThrow())
    val end = pipe.receiveCatching()
    println(end.isClosed)
    println(end.exceptionOrNull() === failure)
    try { pipe.send(12) } catch (e:IllegalStateException) { println(e.message) }
    try { pipe.receive() } catch (e:IllegalStateException) { println(e.message) }
    val rendezvous = Channel<Int>()
    val sender = launch(start = CoroutineStart.UNDISPATCHED) { rendezvous.send(19) }
    rendezvous.close()
    println(rendezvous.receive())
    sender.join()
    println(rendezvous.receiveCatching().isClosed)
    val cleanup = mutableListOf<Int>()
    val pending = Channel<Int>(2, onUndeliveredElement={cleanup.add(it)})
    pending.send(5)
    pending.send(3)
    val job = launch(start=CoroutineStart.UNDISPATCHED) { pending.send(7) }
    job.cancelAndJoin()
    pending.cancel()
    println(cleanup.sorted())
    println(pending.tryReceive().isClosed)
    try { Channel<String>(Channel.CONFLATED, BufferOverflow.DROP_LATEST) }
    catch (e: IllegalArgumentException) { println("invalid") }
    Unit
}
