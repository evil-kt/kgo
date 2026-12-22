import go.context.background
import gokotlin.concurrent.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*

// Only the event loop driving this function can run the producer.
fun main() = runBlocking<Unit> {
    val source = Channel<Int>(2)
    val raw = source.asGo()
    val sum = AtomicLong()
    launch {
        repeat(30) { source.send(it) }
        source.close()
    }
    group {
        repeat(2) { go { for (value in raw) sum.add(value.toLong()) } }
    }
    println(sum.load())

    val entered = Chan<Unit>(1)
    val stopped = Chan<Unit>(1)
    try {
        group(background()) { ctx ->
            go {
                try {
                    runSuspending(ctx) {
                        entered.send(Unit)
                        awaitCancellation()
                    }
                } finally {
                    stopped.send(Unit)
                }
            }
            go {
                entered.receive()
                error("first failure")
            }
        }
    } catch (e: IllegalStateException) {
        println(e.message)
    }
    stopped.receive()
    println("group joined")
}
