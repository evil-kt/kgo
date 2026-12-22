import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private suspend fun immediate(n: Int): Int = n + 1
fun main() = runBlocking {
    val order = mutableListOf<String>()
    val other = launch { order.add("other") }
    var current = 0
    repeat(4096) { current = immediate(current) }
    order.add("value $current")
    yield()
    order.add("yield")
    other.join()
    println(order)
    val emitted = mutableListOf<Int>()
    val observed = mutableListOf<Int>()
    flow {
        repeat(100) { i ->
            emitted.add(i)
            emit(i)
        }
    }.conflate().collect {
        if (observed.isEmpty()) println(emitted.size)
        observed.add(it)
    }
    println(observed)
}
