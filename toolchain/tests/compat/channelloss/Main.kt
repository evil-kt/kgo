import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.selects.select

fun main() = runBlocking {
    val discarded = mutableListOf<Int>()
    val buffered = Channel<Int>(4, onUndeliveredElement = {
        discarded.add(it)
        throw IllegalStateException("lost $it")
    })
    for (i in 1..3) buffered.send(i)
    try { buffered.cancel() } catch (e: RuntimeException) {
        println(e.cause is IllegalStateException)
        println(e.suppressedExceptions.size)
    }
    println(discarded.sorted())
    val closed = Channel<String>(onUndeliveredElement = { error(it) })
    closed.close()
    try { closed.send("closed") } catch (e: RuntimeException) {
        println(e.cause?.message)
        println(e.suppressedExceptions.first() is ClosedSendChannelException)
    }
    val errors = mutableListOf<String>()
    val handler = CoroutineExceptionHandler { _, e -> errors.add(e.cause?.message ?: "none") }
    val ch = Channel<String>(onUndeliveredElement = { error(it) })
    val sender = launch(handler, start = CoroutineStart.UNDISPATCHED) { ch.send("sender") }
    sender.cancelAndJoin()
    val receiver = launch(handler, start = CoroutineStart.UNDISPATCHED) {
        select<Unit> { ch.onReceive { error("unexpected delivery") } }
    }
    ch.send("receiver")
    receiver.cancelAndJoin()
    println(errors)
    ch.cancel()
}
