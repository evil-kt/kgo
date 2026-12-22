import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ChannelResult
import kotlinx.coroutines.runBlocking

private fun failure(result: ChannelResult<Int?>) {
    println(result)
    println(result.getOrNull())
    try {
        println(result.getOrThrow())
    } catch (e: IllegalStateException) {
        println(e.message)
    }
}

fun main() = runBlocking {
    val values = Channel<Int?>(capacity = 2)
    val empty = values.tryReceive()
    failure(empty)
    val noData = values.tryReceive()
    println(empty == noData)
    println(empty.hashCode() == noData.hashCode())
    println(values.trySend(null))
    println(values.trySend(42))
    println(values.trySend(3))
    val n = values.tryReceive()
    println(n.isSuccess)
    println(n)
    println(n.getOrThrow())
    println(n == noData)
    val x = values.tryReceive()
    println(x.getOrNull())
    println(x.getOrThrow())
    println(x.toString())
    println(x.hashCode() == 42.hashCode())
    values.trySend(42)
    println(x == values.receiveCatching())
    values.close()
    val closed = values.receiveCatching()
    failure(closed)
    println(closed == values.tryReceive())
    println(closed == empty)
    println(closed.hashCode() == values.tryReceive().hashCode())
    val failed = Channel<Int?>()
    val cause = IllegalArgumentException("stop")
    failed.close(cause)
    val result = failed.tryReceive()
    println(result.exceptionOrNull() === cause)
    try { result.getOrThrow() } catch (e: IllegalArgumentException) { println(e === cause) }
    println(result == failed.receiveCatching())
    println(result == closed)
    println(result.hashCode() == cause.hashCode())
    Unit
}
