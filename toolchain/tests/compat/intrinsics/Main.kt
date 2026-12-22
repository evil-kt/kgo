import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*
import kotlinx.coroutines.*

private suspend fun deep(n: Int): Int = if(n==0) 0 else deep(n-1)+1
fun main()=runBlocking {
    var calls = 0
    val direct = Continuation<Int>(EmptyCoroutineContext) { calls++;println(it.getOrThrow()) }
    val quick:suspend ()->Int = { deep(512) }
    println(quick.startCoroutineUninterceptedOrReturn(direct))
    println(calls)
    val failing:suspend ()->Int = { throw IllegalStateException("synchronous") }
    try { failing.startCoroutineUninterceptedOrReturn(direct) } catch(e:IllegalStateException) {println(e.message)}
    println(calls)
    val initial = quick.createCoroutineUnintercepted(direct)
    println(calls)
    initial.intercepted().resume(Unit)
    println(calls)
    val withReceiver:suspend String.()->Int = { length }
    println(withReceiver.startCoroutineUninterceptedOrReturn("ab",direct))
    withReceiver.createCoroutineUnintercepted("hello",direct).resume(Unit)
    println(calls)
    var parked:Continuation<Int>? = null
    val wait:suspend () -> Int = {
        val n = suspendCoroutine<Int> { parked = it }
        n+1
    }
    val answer=CompletableDeferred<Int>()
    val done=Continuation<Int>(coroutineContext){ answer.complete(it.getOrThrow()) }
    val start=wait.startCoroutineUninterceptedOrReturn(done)
    println(start === COROUTINE_SUSPENDED)
    println(answer.isCompleted)
    parked!!.resume(41)
    println(answer.await())
}
