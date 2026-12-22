@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlin.coroutines.*
import kotlin.reflect.*
import kotlinx.coroutines.*

private fun erased(value: Any): CancellableContinuation<*> {
    println(value is CancellableContinuation<*>)
    println(CancellableContinuation::class.isInstance(value))
    return CancellableContinuation::class.cast(value)
}

private suspend fun complete(): Any? = suspendCancellableCoroutine<Any?> { source ->
    val narrow: CancellableContinuation<Int> = source
    val seen = erased(narrow)
    println(listOf(narrow === source, seen === source, narrow.context === source.context))
    val key = Any()
    val token = narrow.tryResume(42, key)!!
    println(source.tryResume(42, key) === token)
    println(seen.isCompleted)
    seen.completeResume(token)
}

private suspend fun fail(): Any? = suspendCancellableCoroutine<Any?> { source ->
    val narrowed: CancellableContinuation<String> = source
    val job = IllegalArgumentException("same error")
    narrowed.resumeWithException(job)
}

fun main() = runBlocking {
    println(complete())
    try {
        fail()
    } catch (e: IllegalArgumentException) {
        println(e.message)
    }
    val ready = CompletableDeferred<Unit>()
    var reference: CancellableContinuation<Unit>? = null
    var saved: CancellableContinuation<*>? = null
    var callbacks = 0
    val worker = launch {
        try {
            suspendCancellableCoroutine<Any?> { c ->
                reference = c
                saved = c
                c.invokeOnCancellation { callbacks++ }
                ready.complete(Unit)
            }
        } finally {
            println("closed")
        }
    }
    ready.await()
    println(reference === saved)
    reference!!.resume(Unit)
    worker.cancel()
    worker.join()
    println(callbacks)
    try {
        reference!!.invokeOnCancellation { callbacks++ }
    } catch (_: IllegalStateException) {
        println("duplicate")
    }
    println(callbacks)

    val parent = CompletableDeferred<String>()
    val waiting = async(start = CoroutineStart.UNDISPATCHED) {
        suspendCancellableCoroutine<Any?> { c ->
            val result: CancellableContinuation<String> = c
            result.invokeOnCancellation { parent.complete("cancelled") }
        }
    }
    waiting.cancelAndJoin()
    println(parent.await())
}
