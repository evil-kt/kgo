import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*

fun main() = runBlocking {
    val numbers = produce<Int>(capacity=1) {
        try {
            for (i in 1..5) { yield(); send(i) }
        } finally { println("finished") }
    }
    val squares = produce<Int> {
        for (v in numbers) send(v * v)
    }
    println(squares.toList())
    val source = produce<String> {
        try {
            send("a")
            send("b")
            awaitCancellation()
        } finally { println("cancelled") }
    }
    println(source.receive())
    source.cancel()
    coroutineContext.job.children.forEach { it.join() }
    println(coroutineContext.job.isActive)
    val ready = Channel<Int>()
    val failed = launch {
        try {ready.receiveCatching()} finally {println("cancelled receiver")}
    }
    yield()
    failed.cancelAndJoin()
    println(ready.trySend(42).isFailure)
    println(ready.close())
}
