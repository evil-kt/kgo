@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlin.coroutines.*
import kotlinx.coroutines.sync.*

fun main() = runBlocking {
    val order = mutableListOf<String>()
    val worker = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            suspendCancellableCoroutine<Unit> { c ->
                c.invokeOnCancellation { order.add("hook") }
            }
        } catch (e: CancellationException) {
            order.add("catch")
        } finally {
            order.add("cleanup")
        }
    }
    order.add("before")
    worker.cancel()
    order.add("after")
    yield()
    order.add("yield")
    worker.join()
    println(order)
    val outer = Job()
    val child = Job(outer)
    val nested = launch(child, start = CoroutineStart.UNDISPATCHED) {
        suspendCancellableCoroutine<Unit> { c ->
            c.invokeOnCancellation { order.add("child") }
        }
    }
    outer.cancel()
    println(order.last())
    nested.join()
    outer.join()
    val completion = Job()
    val action: suspend () -> Unit = {
        try {
            suspendCancellableCoroutine<Unit> { c ->
                order.add("entered")
                completion.complete()
                check(c.isCancelled)
            }
        } catch (e: CancellationException) {
            order.add("completed")
        }
    }
    action.startCoroutine(Continuation(completion) { result -> order.add(result.getOrThrow().toString()) })
    println(order)
    val errors = mutableListOf<String>()
    val handler = CoroutineExceptionHandler { _, cause ->
        errors.add(cause.cause?.message ?: "missing")
    }
    launch(handler) {
        suspendCancellableCoroutine<String> { c ->
            c.invokeOnCancellation { throw IllegalArgumentException("first") }
            c.cancel()
            c.resume("value") { throw IllegalStateException("second") }
        }
    }.join()
    println(errors)
    val deferred = CompletableDeferred<Int>()
    val failing = launch(deferred) { error("child") }
    failing.join()
    println(deferred.isCompleted)
    println(deferred.getCompletionExceptionOrNull()?.message)
    println(awaitAll<Unit>())
    try { withTimeout(-7L) { error("must not run") } } catch (e: TimeoutCancellationException) { println(e.message) }
}
