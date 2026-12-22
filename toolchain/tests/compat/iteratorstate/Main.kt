import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*

private fun attempt(it: ChannelIterator<Int>) {
    try {
        println(it.next())
    } catch (e: IllegalStateException) {
        println("not checked")
    } catch (e: ClosedReceiveChannelException) {
        println("closed")
    }
}

fun main() = runBlocking {
    val ch = Channel<Int>(1)
    ch.send(4)
    val cursor = ch.iterator()
    attempt(cursor)
    println(cursor.hasNext())
    attempt(cursor)
    attempt(cursor)
    ch.close()
    attempt(cursor)
    println(cursor.hasNext())
    attempt(cursor)
    attempt(cursor)
}
