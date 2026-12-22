@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlinx.coroutines.*

private fun capture(data: CompletableDeferred<*>) {
    println(data.isCompleted)
    println(data.getCompleted())
}

private class Forward<T>(val owner: CompletableDeferred<T>) : CompletableDeferred<T> by owner

fun main() = runBlocking {
    val signals = mutableListOf<String>()
    val child = launch(start = CoroutineStart.UNDISPATCHED) {
        try { awaitCancellation() }
        finally {
            withContext(NonCancellable) {
                yield()
                signals.add("cleanup")
            }
        }
    }
    child.invokeOnCompletion { signals.add("completion") }
    val registration = child.invokeOnCompletion(onCancelling = true) {
        signals.add(if (it is CancellationException) "cancellation" else "failure")
    }
    child.cancel()
    signals.add("cancel returned")
    child.join()
    registration.dispose()
    child.invokeOnCompletion(invokeImmediately = false) { signals.add("unexpected") }
    child.invokeOnCompletion(onCancelling = true) { signals.add("late") }
    println(signals)

    val job = Job()
    val first = IllegalStateException("first")
    val next = IllegalArgumentException("next")
    job.invokeOnCompletion { throw first }
    job.invokeOnCompletion { throw next }
    try { job.complete() } catch (e: Throwable) {
        println(e.cause === first)
        println(e.suppressedExceptions.single() === next)
    }
    println(job.isCompleted)

    val cell = CompletableDeferred<Int>()
    val view = Forward(cell)
    println(view.complete(7))
    println(cell.await())
    capture(view)
    val unknown: Any = cell
    val projected = unknown as CompletableDeferred<*>
    println(projected.getCompleted())
    println(projected === cell)
    println(projected.completeExceptionally(first))
    println(view.getCompleted())
}
