import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*

class Audit:AbstractCoroutineContextElement(ContinuationInterceptor),ContinuationInterceptor{
    val entries = mutableListOf<String>()
    override fun<T> interceptContinuation(continuation:Continuation<T>):Continuation<T>{
        entries.add("open")
        return Continuation(continuation.context) { result ->
            entries.add("resume")
            continuation.resumeWith(result)
        }
    }
    override fun releaseInterceptedContinuation(continuation:Continuation<*>) {
        entries.add("close")
    }
}

fun main(){
    val audit=Audit()
    val interceptor:ContinuationInterceptor=audit
    val done=Continuation<Int>(audit){ println(it.getOrThrow()) }
    val independent=interceptor.interceptContinuation(done)
    independent.resume(3)
    interceptor.releaseInterceptedContinuation(independent)
    println(audit.entries)
    audit.entries.clear()
    val direct:suspend ()->Int={5}
    val initial=direct.createCoroutineUnintercepted(done)
    println(audit.entries)
    val intercepted=initial.intercepted()
    println(intercepted===initial.intercepted())
    println(audit.entries)
    intercepted.resume(Unit)
    println(audit.entries)
    audit.entries.clear()
    var pending:Continuation<Int>?=null
    val raw:suspend ()->Int={
        val v=suspendCoroutineUninterceptedOrReturn<Int>{ c ->
            pending=c
            COROUTINE_SUSPENDED
        }
        v*2
    }
    raw.startCoroutine(done)
    pending!!.resume(6)
    println(audit.entries)
    audit.entries.clear()
    raw.startCoroutine(done)
    val saved=pending!!
    println(saved.intercepted()===saved.intercepted())
    saved.intercepted().resume(8)
    println(audit.entries)
}
