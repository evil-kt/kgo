import kotlinx.coroutines.*
import kotlin.coroutines.*

fun main() = runBlocking {
    val order = mutableListOf<String>()
    val completed = CompletableDeferred(42)
    val pending = launch { order.add("scheduled") }
    order.add("before")
    println(completed.await())
    order.add("awaited")
    completed.join()
    order.add("joined")
    println(awaitAll(completed, completed))
    order.add("all")
    joinAll(completed,completed)
    order.add("done")
    pending.join()
    println(order)
    order.clear()

    val first=launch(Dispatchers.Unconfined) {
        order.add("A")
        launch(Dispatchers.Unconfined) { order.add("B") }
        order.add("C")
        yield()
        order.add("D")
    }
    order.add("E")
    first.join()
    println(order)
    order.clear()

    val next=CompletableDeferred<Int>()
    val second=launch(Dispatchers.Unconfined) {
        order.add("waiting")
        val value=next.await()
        order.add("value=$value")
    }
    order.add("completing")
    next.complete(7)
    order.add("returned")
    second.join()
    println(order)
    order.clear()
    var saved:Continuation<Unit>? = null
    val third=launch(Dispatchers.Unconfined) {
        suspendCoroutine<Unit> { saved=it }
        order.add("resumed")
    }
    order.add("calling")
    saved!!.resume(Unit)
    order.add("returned")
    third.join()
    println(order)
}
