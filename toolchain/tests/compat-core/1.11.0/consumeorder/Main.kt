@file:OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*

private suspend fun observe(capacity: Int) = coroutineScope {
    val log = mutableListOf<String>()
    val queue = Channel<Int>(capacity, onUndeliveredElement = { log.add("drop $it") })
    val sender = launch {
        try {
            for (n in 0..capacity) {
                queue.send(n)
                log.add("sent $n")
            }
            yield()
            log.add("offer")
            queue.send(20)
        } catch (_: CancellationException) {
            log.add("sender done")
        }
    }
    val receiver = launch {
        try {
            queue.consumeEach { value ->
                log.add("read $value")
                cancel()
            }
        } finally {
            log.add("reader done")
        }
    }
    receiver.join()
    log.add("joined")
    sender.join()
    println(log)
    println(queue.isClosedForReceive)
}

fun main() = runBlocking {
    observe(1)
    observe(2)
    observe(6)
}
