@file:OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
import kotlinx.coroutines.*

fun main() = runBlocking {
    val order = mutableListOf<Int>()
    order.add(1)
    val outer = GlobalScope.launch(Dispatchers.Unconfined) {
        val own = coroutineContext[Job]!!
        order.add(2)
        yield()
        GlobalScope.launch(Dispatchers.Unconfined) {
            order.add(4)
            own.cancel()
            order.add(5)
        }
        order.add(3)
        try {
            yield()
        } finally {
            order.add(6)
        }
    }
    order.add(7)
    outer.join()
    println(order)
}
