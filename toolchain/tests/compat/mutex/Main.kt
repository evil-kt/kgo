import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*

fun main() = runBlocking {
    val m = Mutex()
    val sem = Semaphore(2)
    var count=0
    coroutineScope {
        repeat(20) {
            launch { sem.withPermit { m.withLock { val before=count; yield(); count=before+1 } } }
        }
    }
    println(count)
    println(sem.availablePermits)
    m.lock()
    val waiting=launch {
        try { m.withLock { println("not reached") } } finally {println("cancelled")}
    }
    yield()
    waiting.cancelAndJoin()
    m.unlock()
    println(m.tryLock())
    m.unlock()
}
