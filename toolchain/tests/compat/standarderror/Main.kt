import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.*

private fun library(message: String): CancellationException = CancellationException(message)

fun main() {
    val detail: Any? = 12
    val absent: Any? = null
    val a = AssertionError(detail)
    val b = AssertionError(absent)
    println(a.message)
    println(b.message == null)
    println(b.message)
    val root = IllegalArgumentException("first")
    val cause: Any = root
    val error = AssertionError(cause)
    println(error.cause === root)
    println(error.message?.endsWith("first"))
    println(AssertionError("message", root).cause === root)
    val cancellation: kotlinx.coroutines.CancellationException = library("cancelled")
    println(cancellation.message)
    try {
        throw cancellation
    } catch (e: CancellationException) {
        println(e === cancellation)
    }
    val reason = CancellationException("reason", root)
    println(reason.cause === root)
    val failure = Result.failure<String>(root)
    println(failure.getOrNull())
    println(failure.exceptionOrNull() === root)
    println(Result.success(8).getOrNull())
    runBlocking {
        val started = CompletableDeferred<Unit>()
        val child = launch {
            try {
                started.complete(Unit)
                awaitCancellation()
            } catch (e: CancellationException) {
                println(e === reason)
                println(e.cause === root)
            }
        }
        started.await()
        child.cancel(reason)
        child.join()
        println(child.isCancelled)
    }
}
