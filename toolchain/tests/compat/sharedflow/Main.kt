import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val bus = MutableSharedFlow<Int>(replay=2)
    bus.emit(1)
    bus.emit(2)
    bus.emit(3)
    println(bus.replayCache)
    println(bus.asSharedFlow().take(2).toList())
    bus.resetReplayCache()
    println(bus.replayCache)
    val gate = CompletableDeferred<Unit>()
    val queue = MutableSharedFlow<Int>()
    val a = async(start=CoroutineStart.UNDISPATCHED) { queue.take(2).onEach {gate.await()}.toList() }
    val b = async(start=CoroutineStart.UNDISPATCHED) { queue.take(2).toList() }
    println(queue.subscriptionCount.value)
    println(queue.tryEmit(19))
    queue.emit(7)
    val sending = launch(start=CoroutineStart.UNDISPATCHED) { queue.emit(8) }
    println(sending.isCompleted)
    gate.complete(Unit)
    sending.join()
    println(a.await())
    println(b.await())
    println(queue.subscriptionCount.value)
    println(queue.tryEmit(9))
    val drop = MutableSharedFlow<Int>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val last = async(start=CoroutineStart.UNDISPATCHED) { drop.first() }
    repeat(50){ drop.tryEmit(it) }
    println(last.await())
    val active = launch(start=CoroutineStart.UNDISPATCHED) { queue.collect { } }
    println(queue.subscriptionCount.value)
    active.cancelAndJoin()
    println(queue.subscriptionCount.value)
}
