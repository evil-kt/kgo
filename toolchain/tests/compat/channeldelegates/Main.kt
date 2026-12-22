@file:OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.selects.*

private enum class Space(val slots: Int) {
    ONE(1), TWO(2);

    fun <T> newChannel(): Channel<T> = Channel(slots)
    fun <T> repeatItem(item: T): List<T> = List(slots) { item }
}

private class Sink<T>(val underlying: Channel<T>) : SendChannel<T> by underlying {
    var emitted = 0
    override suspend fun send(element: T) {
        underlying.send(element)
        emitted++
    }
}

private class Source<T>(val underlying: Channel<T>) : ReceiveChannel<T> by underlying {
    var received = 0
    override suspend fun receive(): T {
        val value = underlying.receive()
        received++
        return value
    }
}

private class Duplex<T>(val underlying: Channel<T>) : Channel<T> by underlying

private suspend fun push(target: SendChannel<String>) {
    target.send("first")
    target.send("second")
}
private suspend fun pull(source: ReceiveChannel<String>) {
    println(source.receive())
    println(select<String> { source.onReceive { it } })
}

fun main() = runBlocking {
    println(Space.TWO.repeatItem(42))
    val queue = Space.ONE.newChannel<String>()
    val sink = Sink(queue)
    val source = Source(queue)
    val sending = launch { push(sink) }
    pull(source)
    sending.join()
    println(sink.emitted)
    println(source.received)
    val duplex: Channel<String> = Duplex(queue)
    val erased: Any = duplex
    println(erased is Channel<*>)
    val projected = erased as ReceiveChannel<*>
    println(duplex.trySend("third").isSuccess)
    println(projected.receive())
    println(duplex.close())
    println(projected.isClosedForReceive)
}
