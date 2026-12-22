@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlin.coroutines.*
import kotlinx.coroutines.*

private class Request(ctx: CoroutineContext, ready: Boolean) : AbstractCoroutine<String>(ctx, true, ready) {
    val events = mutableListOf<String>()
    override fun onStart() { events.add("start") }
    override fun onCancelling(cause: Throwable?) { events.add(cause?.message ?: "finishing") }
    override fun onCompleted(value: String) { events.add(value) }
    override fun onCancelled(cause: Throwable, handled: Boolean) { events.add("cancel " + cause.message) }
}

fun main() = runBlocking {
    val task = Request(coroutineContext, false)
    println(task.context.job === task)
    println(task.parent === coroutineContext.job)
    task.invokeOnCompletion { task.events.add("observer") }
    println(task.start())
    println(task.start())
    val child = task.launch(start = CoroutineStart.UNDISPATCHED) {
        yield()
        task.events.add("child")
    }
    val continuation: Continuation<String> = task
    continuation.resume("done")
    println(task.isCompleted)
    child.join()
    task.join()
    println(task.events)
    println(task.isCompleted)
    println(task.parent == null)

    val failed = Request(coroutineContext + NonCancellable, true)
    val reason = IllegalArgumentException("failed")
    println(failed.cancelCoroutine(reason))
    println(failed.isCancelled)
    println(failed.isCompleted)
    failed.resumeWithException(IllegalStateException("secondary"))
    println(failed.events)
    println(reason.suppressedExceptions.size)
    println(failed.isCompleted)
}
