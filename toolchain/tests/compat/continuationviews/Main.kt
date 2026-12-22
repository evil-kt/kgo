import kotlin.coroutines.*

private class Receiver : Continuation<Any?> {
    override val context: CoroutineContext get() = EmptyCoroutineContext
    override fun resumeWith(result: Result<Any?>) {
        println(result.isSuccess)
        println(result.getOrNull())
        println(result.exceptionOrNull()?.message)
    }
}

private fun release(input: Continuation<*>, source: Any) {
    println(input === source)
    println(input.context == EmptyCoroutineContext)
}

private fun deliver(input: Continuation<Int?>, value: Int?) {
    input.resume(value)
}

fun main() {
    val raw = Receiver()
    val typed: Continuation<Int> = raw
    release(typed, raw)
    typed.resume(11)
    deliver(raw, null)
    deliver(raw, 42)
    typed.resumeWithException(IllegalStateException("propagated"))
    val callback = Continuation<String>(EmptyCoroutineContext) { println(it.getOrThrow()) }
    val erased: Continuation<*> = callback
    release(erased, callback)
}
