import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*

private suspend fun round(which: Int) = coroutineScope {
    val events = mutableListOf<String>()
    val queue = Channel<Int>(0, onUndeliveredElement = { events.add("lost") })
    val first = launch {
        events.add("before")
        cancel()
        try {
            when (which) {
                0 -> queue.receive()
                1 -> queue.receiveCatching()
                2 -> queue.iterator().hasNext()
                else -> queue.send(13)
            }
        } catch (e: CancellationException) {
            events.add("cancel")
        }
    }
    val second = launch { events.add("second") }
    first.join()
    second.join()
    println(events)
    queue.cancel()
}

fun main() = runBlocking {
    for (mode in 0..3) round(mode)
}
