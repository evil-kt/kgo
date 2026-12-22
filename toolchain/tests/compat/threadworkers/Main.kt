@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

import kotlin.concurrent.atomics.*
import kotlin.coroutines.*
import kotlinx.coroutines.*

private class Stamp(val job: Job?) {
    val used = AtomicBoolean(false)
}

private class Accounting : ThreadContextElement<Stamp>, AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<Accounting>
    val started = AtomicInt(0)
    val stopped = AtomicInt(0)
    val mismatches = AtomicInt(0)
    override fun updateThreadContext(context: CoroutineContext): Stamp {
        started.incrementAndFetch()
        return Stamp(context[Job])
    }
    override fun restoreThreadContext(context: CoroutineContext, oldState: Stamp) {
        if (oldState.job !== context[Job] || !oldState.used.compareAndSet(false, true)) {
            mismatches.incrementAndFetch()
        }
        stopped.incrementAndFetch()
    }
}

fun main() {
    val element = Accounting()
    val sum = runBlocking {
        coroutineScope {
            (1..100).map { id ->
                async(Dispatchers.Default + element) {
                    yield()
                    withContext(Dispatchers.IO) {
                        yield()
                        check(currentCoroutineContext()[Accounting] === element)
                        id
                    }
                }
            }.awaitAll().sum()
        }
    }
    // kotlinx.coroutines permits restore and the next resumption to overlap.
    runBlocking {
        withTimeout(5000) {
            while (element.started.load() != element.stopped.load()) yield()
        }
    }
    println(sum)
    println(element.started.load() >= 200)
    println(element.mismatches.load())
}
