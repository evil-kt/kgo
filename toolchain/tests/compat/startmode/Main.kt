import kotlinx.coroutines.*

fun main() = runBlocking {
    var n = 0
    val lazy = async(start = CoroutineStart.LAZY) { n++;delay(1);42 }
    println(lazy.isActive)
    println(n)
    println(lazy.start())
    println(lazy.start())
    println(lazy.await())
    println(n)
    val cancelled = launch(start = CoroutineStart.LAZY) { n++ }
    cancelled.cancelAndJoin()
    println(n)
    println(cancelled.isCancelled)
    val now = launch(start = CoroutineStart.UNDISPATCHED) {
        println("first")
        yield()
        println("last")
    }
    println("middle")
    now.join()
    val x=async(start=CoroutineStart.LAZY) { 2 }
    val y=async(start=CoroutineStart.LAZY) { 40 }
    println(awaitAll(x,y).sum())
}
