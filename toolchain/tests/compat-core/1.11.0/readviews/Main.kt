@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.selects.*
import kotlinx.coroutines.flow.*

private fun inspect(value: Any) {
    println(listOf(value is Deferred<*>, value is CompletableDeferred<*>, value is CompletableJob))
}

private suspend fun observe(shared: SharedFlow<Int>, action: suspend (Int) -> Unit): Nothing =
    shared.collectLatest(action)

fun main() = runBlocking {
    val gate = CompletableDeferred<Int>()
    val view = gate.asDeferred()
    val wider: Deferred<Number> = view
    inspect(gate)
    inspect(view)
    inspect(wider)
    println(listOf(view !== gate, wider === view, view !== gate.asDeferred()))
    val pending = async(start = CoroutineStart.UNDISPATCHED) { wider.await() }
    println(gate.complete(42))
    println(pending.await())
    println(view.await())
    println(select<Int> { view.onAwait { it + 1 } })
    val second = CompletableDeferred<String>()
    val hidden = second.asDeferred()
    hidden.cancel()
    println(listOf(hidden.isCancelled, second.isCancelled))
    val failed = CompletableDeferred<Int>()
    val handle = failed.asDeferred()
    val error = IllegalArgumentException("invalid")
    failed.completeExceptionally(error)
    try {
        handle.await()
    } catch (caught: IllegalArgumentException) {
        println(caught === error)
    }

    val mutable = MutableStateFlow(1)
    val named: StateFlow<Int> = mutable.onSubscription {
        emit(10)
        yield()
        emit(11)
    }
    val chained = named.onSubscription { emit(12) }
    println(chained.value)
    mutable.value = 2
    println(chained.value)
    println(chained.take(4).toList())
    println(chained is MutableStateFlow<*>)
    val plain: Flow<Int> = chained.asFlow()
    println(plain is SharedFlow<*>)
    println(plain.take(4).toList())
    val seen = CompletableDeferred<Int>()
    val job = launch { observe(mutable) { seen.complete(it); awaitCancellation() } }
    println(seen.await())
    job.cancelAndJoin()
    println(mutable.subscriptionCount.value)
}
