import kotlin.coroutines.*

class Done : Continuation<Int> {
    override val context: CoroutineContext = EmptyCoroutineContext
    override fun resumeWith(result: Result<Int>) { println(result.getOrThrow()) }
}
fun main() {
    val f:suspend ()->Int = { 42 }
    val c:Continuation<Int> = Done()
    f.startCoroutine(c)
    f.startCoroutine(object:Continuation<Int>{
        override val context: CoroutineContext = EmptyCoroutineContext
        override fun resumeWith(result: Result<Int>){println(result.getOrThrow() + 1)}
    })
    val bad:suspend ()->Int = { throw IllegalStateException("boom") }
    bad.startCoroutine(object:Continuation<Int>{
        override val context: CoroutineContext = EmptyCoroutineContext
        override fun resumeWith(result: Result<Int>){println(result.exceptionOrNull()?.message)}
    })
}
