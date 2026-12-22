import kotlinx.coroutines.*
import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*

suspend fun CoroutineScope.later(n:Int):Int = suspendCoroutine { cont ->
    launch { delay(1);cont.resume(n+1) }
}
fun main()=runBlocking {
    val x=suspendCoroutine<Int> { it.resume(40) }
    println(later(later(x)))
    try {
        suspendCoroutine<Int> { it.resumeWithException(IllegalStateException("callback")) }
    } catch(e:IllegalStateException) {println(e.message)}
    val job=launch {
        try {
            suspendCancellableCoroutine<Int> { c ->
                println(c.isActive)
                c.invokeOnCancellation {println("dispose")}
            }
        } finally { println("cleaned") }
    }
    yield()
    job.cancelAndJoin()
    println(job.isCancelled)
    val block: suspend () -> Int = {42}
    val completion = Continuation<Int>(EmptyCoroutineContext) { r->println(r.getOrThrow()) }
    val start=block.createCoroutine(completion)
    start.resume(Unit)
    try {start.resume(Unit)}catch(e:IllegalStateException){println("once")}
    block.startCoroutine(completion)
    println(suspendCoroutineUninterceptedOrReturn<Int>{42})
    println(suspendCoroutineUninterceptedOrReturn<Int>{it.resume(7);COROUTINE_SUSPENDED})
}
