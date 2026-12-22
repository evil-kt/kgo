@file:Suppress("DEPRECATION")
@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex

fun main() = runBlocking {
    val m = Mutex()
    val owner = Any()
    val tag = select {
        m.onLock(owner) { if (it === m) "acquired" else "other" }
    }
    println(tag)
    println(m.holdsLock(owner))
    try {
        select { m.onLock(owner) { println("unexpected") } }
    } catch (e: IllegalStateException) {
        println("already locked")
    }
    val input = Channel<String>(1)
    input.send("channel")
    println(select<String> {
        m.onLock { "unexpected" }
        input.onReceive { it }
    })
    m.unlock(owner)
    println(m.isLocked)
    m.lock()
    val worker = launch(start = CoroutineStart.UNDISPATCHED) {
        select { m.onLock(owner) { error("cancelled waiter must not run") } }
    }
    m.unlock()
    worker.cancelAndJoin()
    println(m.tryLock(owner))
    m.unlock(owner)
    val events = mutableListOf<Int>()
    m.lock()
    val first = launch(start = CoroutineStart.UNDISPATCHED) {
        select<Unit> { m.onLock { events.add(1); m.unlock() } }
    }
    val second = launch(start = CoroutineStart.UNDISPATCHED) {
        m.lock()
        events.add(2)
        m.unlock()
    }
    m.unlock()
    joinAll(first, second)
    println(events)
    println(m.isLocked)
    input.close()
    Unit
}
