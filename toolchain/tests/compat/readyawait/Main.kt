import kotlinx.coroutines.*
fun main() = runBlocking {
    val events=mutableListOf<Int>()
    val a=launch(start=CoroutineStart.LAZY){events.add(1);yield();events.add(2)}
    val b=launch(start=CoroutineStart.LAZY){events.add(3);yield();events.add(4)}
    joinAll(a,b)
    println(events)
    val completed=CompletableDeferred(9)
    val cancelled=launch {
        cancel()
        try {
            println(completed.await())
            delay(0)
            delay(-1)
            println("ready")
            completed.join()
            println("unexpected")
        } catch(e:CancellationException){println("cancelled")}
    }
    cancelled.join()
    val paused=launch(start=CoroutineStart.UNDISPATCHED){
        try { delay(Long.MAX_VALUE) } finally {println("released")}
    }
    paused.cancelAndJoin()
    println(coroutineContext.job.children.none())
}
