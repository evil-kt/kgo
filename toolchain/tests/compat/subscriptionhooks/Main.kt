import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val source = MutableSharedFlow<Int>(replay = 1)
    source.emit(8)
    val pipeline = source.onSubscription {
        println(source.subscriptionCount.value)
        yield()
        emit(1)
    }.onSubscription {
        emit(2)
        yield()
    }
    println(pipeline.replayCache)
    println(pipeline.take(3).toList())
    println(source.subscriptionCount.value)
    println(pipeline.first())
    println(source.subscriptionCount.value)
    val fresh = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val pending = fresh.onSubscription {
        check(fresh.tryEmit(9))
        yield()
        emit(7)
    }
    println(pending.take(2).toList())
    println(fresh.subscriptionCount.value)
    val signal = CompletableDeferred<Unit>()
    val collecting = launch {
        pending.onSubscription { signal.complete(Unit); awaitCancellation() }.collect()
    }
    signal.await()
    println(fresh.subscriptionCount.value)
    collecting.cancelAndJoin()
    println(fresh.subscriptionCount.value)
    val failure = IllegalStateException("subscription")
    try {
        source.onSubscription { throw failure }.collect()
    } catch (e: IllegalStateException) { println(e === failure) }
    println(source.subscriptionCount.value)
}
