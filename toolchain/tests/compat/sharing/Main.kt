import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main()=runBlocking {
    val eagerDone = CompletableDeferred<Unit>()
    val eager = flow { emit(2);emit(3);eagerDone.complete(Unit) }.stateIn(this,SharingStarted.Eagerly,1)
    println(eager.value)
    eagerDone.await()
    println(eager.value)
    var count=0
    val lazy = flow {
        count++
        emit(7)
        emit(9)
    }.shareIn(this,SharingStarted.Lazily,1)
    yield()
    println(count)
    println(lazy.take(2).toList())
    println(lazy.replayCache)
    println(count)
    val single=flowOf(42).stateIn(this)
    println(single.value)
    val scope=CoroutineScope(coroutineContext + SupervisorJob(coroutineContext.job))
    val stopped=CompletableDeferred<Unit>()
    val active=flow {
        try {
            emit(11)
            awaitCancellation()
        } finally { stopped.complete(Unit) }
    }.stateIn(scope,SharingStarted.WhileSubscribed(0,0),-1)
    println(active.value)
    println(withTimeout(2000L) {active.first {it==11}})
    withTimeout(2000L) {stopped.await()}
    withTimeout(2000L) { while (active.value != -1)yield() }
    println(active.value)
    scope.cancel()
    Unit
}
