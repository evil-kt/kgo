@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import kotlinx.coroutines.selects.*

private class Clock : CoroutineDispatcher(), Delay {
    private inner class Alarm(val whenDue: Long, val command: Runnable) : DisposableHandle {
        override fun dispose() { queue.remove(this) }
    }

    private val queue = mutableListOf<Alarm>()
    var time = 0L
        private set

    override fun isDispatchNeeded(context: CoroutineContext) = false
    override fun dispatch(context: CoroutineContext, block: Runnable) { block.run() }
    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle {
        val alarm = Alarm(time + timeMillis, block)
        queue.add(alarm)
        return alarm
    }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        val alarm = invokeOnTimeout(timeMillis, Runnable {
            with(continuation) { resumeUndispatched(Unit) }
        }, continuation.context)
        continuation.invokeOnCancellation { alarm.dispose() }
    }
    fun advance() {
        val alarm = queue.minByOrNull { it.whenDue } ?: error("no alarm")
        queue.remove(alarm)
        time = alarm.whenDue
        alarm.command.run()
    }
    fun pending() = queue.size
}

fun main() = runBlocking {
    val clock = Clock()
    val task = async(clock) {
        delay(1_000_000)
        val result = select<String> {
            onTimeout(60) { "late" }
            onTimeout(25) { "first" }
        }
        println(result)
        delay(90)
        clock.time
    }
    println(clock.pending())
    repeat(3) { clock.advance() }
    println(task.await())
    println(clock.pending())
    val cancelled = launch(clock) { delay(7_000) }
    println(clock.pending())
    cancelled.cancelAndJoin()
    println(clock.pending())
}
