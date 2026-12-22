@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlin.coroutines.*

fun main() = runBlocking {
    val id = Any()
    println(suspendCancellableCoroutine<Int> { c ->
        val t = c.tryResume(42,id)!!
        println(c.isCompleted)
        println(c.tryResume(42,id) === t)
        println(c.tryResume(99) == null)
        c.completeResume(t)
    })
    val cause = IllegalArgumentException("error")
    try {
        suspendCancellableCoroutine<Int> { c ->
            val token = c.tryResumeWithException(cause)!!
            println(c.tryResume(2)==null)
            c.completeResume(token)
        }
    } catch(e:IllegalArgumentException){println(e === cause)}
    val ready=CompletableDeferred<CancellableContinuation<Int>>()
    var discarded=0
    val task=launch {
        try {
            val v=suspendCancellableCoroutine<Int> { c -> ready.complete(c) }
            println("unexpected $v")
        } finally { println("unwind") }
    }
    val c=ready.await()
    c.invokeOnCancellation { discarded++ }
    c.resume(3) { _:Throwable -> discarded+=10 }
    task.cancelAndJoin()
    println(discarded)
    println(c.isCancelled)
    val late=CompletableDeferred<CancellableContinuation<String>>()
    val parent = launch { suspendCancellableCoroutine<String> { late.complete(it) } }
    val cancelled=late.await()
    parent.cancelAndJoin()
    println(cancelled.tryResume("unused")==null)
    cancelled.resume("late") { _:Throwable -> println("released") }
    println(currentCoroutineContext().job.children.none())
}
