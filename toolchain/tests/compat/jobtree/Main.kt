@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlin.coroutines.*

fun main() = runBlocking(CoroutineName("root")) {
    val root = currentCoroutineContext().job
    val gate = CompletableDeferred<Unit>()
    val info = CompletableDeferred<Job>()
    val lazy = async(start = CoroutineStart.LAZY) {
        val me = currentCoroutineContext().job
        info.complete(me)
        gate.await()
        42
    }
    println(root.children.single() === lazy)
    println(lazy.parent === root)
    lazy.start()
    println(info.await() === lazy)
    gate.complete(Unit)
    println(lazy.await())
    println(lazy.parent == null)
    println(root.children.none())
    val order = mutableListOf<String>()
    val sibling = launch { order.add("queued") }
    order.add("start")
    coroutineScope {
        val inner = currentCoroutineContext().job
        println(inner.parent === root)
        println(root.children.any { it === inner })
        order.add("inner")
        withContext(CoroutineName("same")) {
            order.add("context")
            println(currentCoroutineContext().job.parent === inner)
        }
        order.add("after")
    }
    order.add("outer")
    sibling.join()
    println(order)
    try {
        coroutineScope {
            launch { yield(); throw IllegalStateException("caught") }
            awaitCancellation()
        }
    } catch (e: IllegalStateException) {
        println(e.message)
    }
    println(root.isActive)
    val control = SupervisorJob()
    withContext(control) { println(currentCoroutineContext().job.parent === control) }
    control.complete()
    println(root.children.none())
}
