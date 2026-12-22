@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlinx.coroutines.*
import kotlin.coroutines.*

private class Queue : CoroutineDispatcher() {
    val tasks = ArrayDeque<Runnable>()
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        tasks.addLast(block)
    }
    fun step() { tasks.removeFirst().run() }
}

private suspend fun attempt(owner: CoroutineScope, matching: Boolean, fail: Boolean) {
    val queue = Queue()
    val target = if (matching) queue else Queue()
    var saved: CancellableContinuation<Int>? = null
    val failure = IllegalArgumentException("direct")
    val work = owner.async(queue) {
        try {
            val x = suspendCancellableCoroutine<Int> { saved = it }
            x + 3
        } catch (e: IllegalArgumentException) {
            check(e === failure)
            -1
        }
    }
    queue.step()
    println(work.isCompleted)
    with(saved!!) {
        if (fail) target.resumeUndispatchedWithException(failure)
        else target.resumeUndispatched(17)
    }
    println(work.isCompleted)
    println(queue.tasks.size)
    if (!matching) queue.step()
    println(work.await())
}

fun main() = runBlocking {
    attempt(this, true, false)
    attempt(this, false, false)
    attempt(this, true, true)
    attempt(this, false, true)
    val error = runCatching { Dispatchers.Unconfined.limitedParallelism(2) }.exceptionOrNull()
    println(error is UnsupportedOperationException)
}
