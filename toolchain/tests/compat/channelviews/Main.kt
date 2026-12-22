@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.selects.select

private suspend fun drain(input: ReceiveChannel<*>): List<Any?> {
    val values = mutableListOf<Any?>()
    for (item in input) values.add(item)
    return values
}

fun main() = runBlocking {
    val ints = Channel<Int?>(1)
    val view: ReceiveChannel<Any?> = ints
    println(view === ints)
    launch { ints.send(7); ints.send(null); ints.send(9); ints.close() }
    println(select<Any?> { view.onReceive { it } })
    println(view.receiveCatching().isSuccess)
    println(drain(ints))
    val sink = Channel<Any?>()
    val output: SendChannel<String> = sink
    launch { output.send("sent"); output.close() }
    println(sink.receive())
    println(sink.receiveCatching().isClosed)
    val asAny: Any = ints
    println(asAny is Channel<*>)
    println(asAny is ProducerScope<*>)
    println((asAny as? Job) == null)

    val events = mutableListOf<String>()
    val source = produce<Int>(capacity = 1, start = CoroutineStart.UNDISPATCHED,
        onCompletion = { events.add(if (it == null) "done" else "failed") }) {
        send(11)
        events.add("sent")
    }
    val job = source as Job
    job.join()
    println(job.isCompleted)
    println(job === source)
    println(job is ProducerScope<*>)
    println(events)
    try {
        (source as ProducerScope<*>).awaitClose()
    } catch (e: IllegalStateException) { println("wrong context") }
    println(source.receive())
    println(source.receiveCatching().isClosed)

    val cause = IllegalStateException("consumer")
    val channel = Channel<Int>()
    try {
        channel.consume { throw cause }
    } catch (e: IllegalStateException) { println(e === cause) }
    println(channel.receiveCatching().exceptionOrNull()?.cause === cause)
}
