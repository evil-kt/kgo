@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlinx.coroutines.*

private class RetryError(val id: Int) : IllegalStateException("retry"), CopyableThrowable<RetryError> {
    override fun createCopy(): RetryError = RetryError(id)
}

private fun copy(source: CopyableThrowable<RetryError>) = source.createCopy()

fun main() = runBlocking {
    val observed = CompletableDeferred<Throwable>()
    val callback = CoroutineExceptionHandler { _, failure -> observed.complete(failure) }
    val task = launch(callback) { yield() }
    val failure = IllegalStateException("completion")
    task.invokeOnCompletion { throw failure }
    task.join()
    val wrapped = withTimeoutOrNull(2000) { observed.await() }
    println(wrapped is CompletionHandlerException)
    println(wrapped?.cause === failure)
    println(task.isCancelled)
    val original = RetryError(17)
    val again = copy(original)
    println(again !== original)
    println(again?.id)
    try {
        withTimeout(1) { awaitCancellation() }
    } catch (e: TimeoutCancellationException) {
        val secondary = e.createCopy()
        println(secondary !== e)
        println(secondary.cause === e)
    }
}
