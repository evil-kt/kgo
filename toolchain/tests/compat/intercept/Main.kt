import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*

class Recorder : AbstractCoroutineContextElement(ContinuationInterceptor), ContinuationInterceptor {
    var opened = 0
    var closed = 0
    override fun <T> interceptContinuation(continuation: Continuation<T>): Continuation<T> {
        println("intercept")
        opened++
        return Continuation(continuation.context) { r ->
            println(if(r.isFailure) "failed" else "resume")
            continuation.resumeWith(r)
        }
    }
    override fun releaseInterceptedContinuation(continuation: Continuation<*>) {
        println("release")
        closed++
    }
}

fun main() {
    val recorder = Recorder()
    val completion = Continuation<Int>(recorder) { result ->
        println(result.getOrNull())
    }
    var waiting:Continuation<Int>?=null
    val operation: suspend () -> Int = {
        println("body")
        val x = suspendCoroutine<Int> { waiting = it }
        val y = suspendCoroutine<Int> { waiting = it }
        x+y
    }
    operation.startCoroutine(completion)
    println("one")
    waiting!!.resume(20)
    println("two")
    waiting!!.resume(22)
    println(recorder.opened)
    println(recorder.closed)
    val start = operation.createCoroutine(completion)
    println("created")
    start.resume(Unit)
    waiting!!.resumeWithException(IllegalArgumentException("oops"))
    println(recorder.opened)
    println(recorder.closed)
    val immediate:suspend ()->Int = { suspendCoroutine { it.resume(77) } }
    immediate.startCoroutine(completion)
    val plain:suspend ()->Int = { 123 }
    println(plain.startCoroutineUninterceptedOrReturn(completion))
    println(recorder.opened==recorder.closed)
}
