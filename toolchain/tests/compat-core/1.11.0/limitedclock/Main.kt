@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)
import kotlin.coroutines.*
import kotlinx.coroutines.*
import kotlinx.coroutines.selects.*

private class Clock : CoroutineDispatcher(), Delay {
    private class Alarm(val scheduled: Long, val block: Runnable)
    private val alarms = mutableListOf<Alarm>()
    var now = 0L
        private set

    override fun dispatch(context: CoroutineContext, block: Runnable) { block.run() }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        val ticket = invokeOnTimeout(timeMillis, Runnable { continuation.resume(Unit) }, continuation.context)
        continuation.invokeOnCancellation { ticket.dispose() }
    }
    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle {
        val entry = Alarm(now + timeMillis, block)
        alarms.add(entry)
        return DisposableHandle { alarms.remove(entry) }
    }

    fun pending() = alarms.size
    fun runNext() {
        val next = alarms.minByOrNull { it.scheduled } ?: error("clock lost a timer")
        now = next.scheduled
        alarms.remove(next)
        next.block.run()
    }
}

fun main() = runBlocking {
    val clock = Clock()
    val view = clock.limitedParallelism(3).limitedParallelism(1, "records")
    val operation = async(view) {
        delay(20_000)
        val value = select<String> {
            onTimeout(2_000) { "first" }
            onTimeout(7_000) { "second" }
        }
        println(value)
        withTimeoutOrNull(500) { delay(50_000); "wrong" }
    }
    repeat(3) {
        println(clock.pending())
        clock.runNext()
    }
    println(operation.await())
    println(clock.now)
    println(clock.pending())
    val parked = launch(view) { delay(30_000) }
    println(clock.pending())
    parked.cancelAndJoin()
    println(clock.pending())
}
