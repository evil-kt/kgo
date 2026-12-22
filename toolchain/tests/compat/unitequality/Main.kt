import kotlin.coroutines.*

private fun marker(): Unit { println("effect") }
fun main() {
    val erased: Any? = Unit
    println(erased === Unit)
    println(Unit === erased)
    println(Unit !== erased)
    println(marker() === erased)
    val empty: CoroutineContext = EmptyCoroutineContext
    println(empty === EmptyCoroutineContext)
    println(EmptyCoroutineContext.hashCode())
    println(EmptyCoroutineContext.toString())
    println(EmptyCoroutineContext.fold(19) { acc, _ -> acc + 1 })
    println(EmptyCoroutineContext[ContinuationInterceptor] == null)
    println(EmptyCoroutineContext.minusKey(ContinuationInterceptor) === empty)
}
