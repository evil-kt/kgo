@file:OptIn(kotlin.coroutines.ExperimentalStdlibCoroutineSupportApi::class)
import kotlin.coroutines.debug.StackTraceRecoverable
import kotlinx.coroutines.*

class Recoverable(val reason:String, original:Throwable?) :
    IllegalStateException(reason,original),StackTraceRecoverable<Recoverable> {
    override fun copyForStackTraceRecovery(): Recoverable = Recoverable(reason,this)
}
fun recover(x:StackTraceRecoverable<Recoverable>) = x.copyForStackTraceRecovery()

fun main() = runBlocking {
    val root = Recoverable("root",null)
    val copy = recover(root)!!
    println(copy !== root)
    println(copy.cause === root)
    println(copy.message)
    val first = IllegalStateException("first")
    val second = IllegalArgumentException("second")
    first.addSuppressed(second)
    second.addSuppressed(first)
    val trace = first.stackTraceToString()
    println(trace.contains("Suppressed:"))
    println(trace.contains("CIRCULAR REFERENCE"))
    println(trace.indexOf("first") < trace.indexOf("second"))
    val started = CompletableDeferred<Unit>()
    try {
        coroutineScope {
            launch {
                try {
                    started.complete(Unit)
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) { yield() }
                    throw IllegalStateException("cleanup")
                }
            }
            started.await()
            throw IllegalArgumentException("task")
        }
    } catch (e:Throwable) {
        println(e.message)
        println(e.suppressedExceptions.map { it.message })
        val text=e.stackTraceToString()
        println(text.contains("Suppressed:"))
        println(text.contains("cleanup"))
    }
    println(currentCoroutineContext().job.isActive)
}
