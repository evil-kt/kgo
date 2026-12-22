import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*
private inline fun assertTrue(actual: Boolean) { if (!actual) throw AssertionError("expected true") }
private inline fun assertEquals(expected: Int, actual: Int) { if (expected != actual) throw AssertionError("mismatch") }

private inline fun <T> around(action: () -> T): T {
    try { return action() } finally { println("finally") }
}

private suspend inline fun <T> suspended(action: () -> T): T {
    yield()
    try { return action() } finally { println("cleanup") }
}

fun main() = runBlocking {
    val mutex = Mutex()
    val permits = Semaphore(1)
    mutex.withLock { assertTrue(mutex.isLocked) }
    println(mutex.isLocked)
    permits.withPermit { assertEquals(0, permits.availablePermits) }
    println(permits.availablePermits)
    around { if (mutex.isLocked) error("busy") }
    suspended { if (permits.availablePermits == 0) error("busy") }
    println("done")
}
