import kotlinx.coroutines.*

private suspend fun checked(dispatcher: kotlin.coroutines.CoroutineContext) {
    val original = IllegalStateException("child")
    val log = mutableListOf<String>()
    try {
        coroutineScope {
            try {
                async<Int>(dispatcher) { throw original }.await()
            } catch (e: IllegalStateException) {
                log.add(if (e === original) "child" else "wrapper")
                log.add(if (isActive) "active" else "cancelled")
            } finally { log.add("cleanup") }
            log.add("after")
        }
    } catch (e: IllegalStateException) {
        log.add(if (e === original) "scope" else "wrapper")
    }
    println(log)
}

fun main() = runBlocking {
    checked(kotlin.coroutines.EmptyCoroutineContext)
    checked(Dispatchers.Unconfined)
    val pending = CompletableDeferred<Int>()
    val task = launch(start = CoroutineStart.UNDISPATCHED) {
        try { pending.await() } catch (e: CancellationException) { println(e.message) }
    }
    task.cancel(CancellationException("external"))
    pending.completeExceptionally(IllegalArgumentException("late"))
    task.join()
    println(pending.isCancelled)
}
