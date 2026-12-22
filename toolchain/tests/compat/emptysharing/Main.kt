import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val result = async(start = CoroutineStart.UNDISPATCHED) {
        try {
            emptyFlow<Int>().stateIn(this)
            "returned"
        } catch (missing: NoSuchElementException) {
            missing.message
        }
    }
    // All work uses the caller's event loop. Allow the collector to finish
    // and a completion, if any, to reach the waiting coroutine.
    repeat(4) { yield() }
    println(if (result.isCompleted) result.await() else "waiting")
    result.cancelAndJoin()
    println(isActive)
    println(flowOf<Int?>(null).stateIn(this).value)
    println(flowOf(8, 9).stateIn(this).value)
}
