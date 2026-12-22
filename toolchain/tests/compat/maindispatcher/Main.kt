@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.DelicateCoroutinesApi::class)

import kotlin.coroutines.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*

private class TestLoop : MainCoroutineDispatcher() {
    override val immediate: MainCoroutineDispatcher get() = this
    override fun isDispatchNeeded(context: CoroutineContext) = false
    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
}

private fun shutdown(d: CloseableCoroutineDispatcher) = d.close()

fun main() {
    val main = Dispatchers.Main
    println(main.toString().startsWith("Dispatchers.Main"))
    println(main === main.immediate)
    println(runCatching { main.limitedParallelism(2) }.exceptionOrNull() is IllegalStateException)
    println(runCatching { main.isDispatchNeeded(EmptyCoroutineContext) }.exceptionOrNull() is IllegalStateException)
    val owner = MainScope()
    println(owner.coroutineContext[ContinuationInterceptor] === main)
    println(owner.isActive)
    owner.cancel()
    println(owner.isActive)
    val loop: MainCoroutineDispatcher = TestLoop()
    println(loop.immediate === loop)
    println(loop.limitedParallelism(3) === loop)
    println(runCatching { loop.limitedParallelism(0) }.isFailure)
    val resource = newSingleThreadContext("solo")
    runBlocking {
        println(loop { yield(); 8 })
        println(withContext(resource) { yield(); 9 })
        println(Dispatchers.Default { currentCoroutineContext()[ContinuationInterceptor] === Dispatchers.Default })
        println(runCatching { withContext(main) { error("not installed") } }.exceptionOrNull() is IllegalStateException)
        println(currentCoroutineContext().isActive)
    }
    shutdown(resource)
    println(runCatching { newFixedThreadPoolContext(0, "bad") }.isFailure)
    println(Channel.DEFAULT_BUFFER_PROPERTY_NAME)
    println(DEFAULT_CONCURRENCY_PROPERTY_NAME)
    println(DEFAULT_CONCURRENCY)
}
