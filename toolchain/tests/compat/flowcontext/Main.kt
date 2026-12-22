import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.*

fun main() = runBlocking(CoroutineName("collector")) {
    val source = flow {
        val where = currentCoroutineContext()[CoroutineName]?.name
        emit(where)
        yield()
        emit(currentCoroutineContext()[CoroutineName]?.name)
    }
    source.flowOn(Dispatchers.Default + CoroutineName("producer")).collect {
        val collector = currentCoroutineContext()[CoroutineName]?.name
        println("$it -> $collector")
    }
    println((1..8).asFlow().buffer(2).map { delay(1);it*2 }.toList())
    val closed = CompletableDeferred<Unit>()
    val infinite = flow {
        try { var i = 0; while(true)emit(++i) }
        finally { closed.complete(Unit) }
    }
    println(infinite.buffer(1).take(3).toList())
    println(closed.isCompleted)
    println(channelFlow { send(1); launch { delay(1);send(2) } }.toList())
    val done = CompletableDeferred<Unit>()
    val callback = callbackFlow<Int> {
        trySend(123)
        awaitClose { done.complete(Unit) }
    }
    println(callback.first())
    println(done.isCompleted)
    println(flowOf(10,20).produceIn(this).toList())
    val queue = Channel<Int>(2)
    queue.send(1)
    queue.close()
    val once = queue.consumeAsFlow()
    println(once.first())
    try { once.collect() } catch(e: IllegalStateException) { println("once") }
    try { flowOf(1).flowOn(Job()).toList() } catch(e: IllegalArgumentException) { println("no job") }
    Unit
}
