@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class, ExperimentalStdlibApi::class)
import kotlin.coroutines.*
import kotlinx.coroutines.*

class CountingDispatcher : CoroutineDispatcher() {
    var yields = 0
    val names = mutableListOf<String>()
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        names.add(context[CoroutineName]?.name ?: "unnamed")
        block.run()
    }
    override fun dispatchYield(context: CoroutineContext, block: Runnable) {
        yields++
        block.run()
    }
}

class Immediate : CoroutineDispatcher() {
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = false
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        error("Unexpected dispatch")
    }
}

fun main() = runBlocking {
    val d = CountingDispatcher()
    // This dispatcher executes inline. Completing the deferred from the
    // caller guarantees a real suspension even on a heavily loaded host.
    val gate = CompletableDeferred<Int>()
    val item = async(d + CoroutineName("worker")) {
        println(currentCoroutineContext()[ContinuationInterceptor] === d)
        println(currentCoroutineContext()[CoroutineDispatcher] === d)
        yield()
        gate.await()
    }
    gate.complete(7)
    println(item.await())
    println(d.yields)
    println(d.names)
    val other = Immediate()
    println(withContext(other) { delay(2); 42 })
    val ready = CompletableDeferred<Unit>()
    val task = launch(CoroutineName("cancel") + d) {
        try {
            ready.complete(Unit)
            awaitCancellation()
        } finally { println("cleaned") }
    }
    ready.await()
    task.cancelAndJoin()
    println(task.isCancelled)
    println(d.names)
    val asBase: CoroutineDispatcher = d
    asBase.dispatch(CoroutineName("manual")) { println("dispatched") }
    println(d.names.last())
}
