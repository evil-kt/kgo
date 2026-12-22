@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlin.coroutines.*

private fun inspect(job: Job) {
    println(job.isActive)
    println(job.isCancelled)
    println(job.isCompleted)
    println(job.start())
    println(job.children.count())
    println(job.parent == null)
    val handle = job.invokeOnCompletion { error("NonCancellable completed") }
    handle.dispose()
    job.cancel(CancellationException("unused"))
    println(job.isActive)
    println(runCatching { job.getCancellationException() }.exceptionOrNull() is IllegalStateException)
    println(runCatching { job.onJoin }.exceptionOrNull() is UnsupportedOperationException)
}

fun main() = runBlocking {
    inspect(NonCancellable)
    println(NonCancellable.key === Job)
    println(NonCancellable[Job] === NonCancellable)
    println(NonCancellable.toString())
    println(runCatching { NonCancellable.join() }.exceptionOrNull() is UnsupportedOperationException)
    val complete = Job()
    val order = mutableListOf<Int>()
    complete.invokeOnCompletion { order.add(1) }
    val removed = complete.invokeOnCompletion { order.add(2) }
    complete.invokeOnCompletion { order.add(3) }
    removed.dispose()
    complete.complete()
    complete.invokeOnCompletion { order.add(4) }
    println(order)
    val reported = CompletableDeferred<String>()
    val handler = CoroutineExceptionHandler { _, failure -> reported.complete(failure.message ?: "?") }
    val global = GlobalScope.launch(handler) { error("global failure") }
    global.join()
    println(withTimeoutOrNull(3000) { reported.await() })
    println(global.isCancelled)
    val reportedLocal = CompletableDeferred<String>()
    val owner = CoroutineScope(Job() + CoroutineExceptionHandler { _, failure -> reportedLocal.complete(failure.message ?: "") })
    owner.launch { error("local failure") }.join()
    println(withTimeoutOrNull(3000) { reportedLocal.await() })
    println(owner.isActive)
}
