import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*
import kotlin.reflect.*

private fun inspect(v: Any?) {
    println(listOf(v is Mutex, v is Semaphore, Mutex::class.isInstance(v), Semaphore::class.isInstance(v)))
    println((v as? Mutex)?.isLocked)
    println(Semaphore::class.safeCast(v)?.availablePermits)
    when (v) {
        is Mutex -> println("mutex")
        is Semaphore -> println("semaphore")
        else -> println("other")
    }
}

fun main() = runBlocking {
    inspect(Mutex())
    inspect(Mutex(locked = true))
    inspect(Semaphore(1))
    inspect(Semaphore(permits = 7, acquiredPermits = 2))
    inspect(null)
    val mutex: Mutex = Mutex()
    println(mutex is Semaphore)
    val semaphore: Semaphore = Semaphore(1)
    println(semaphore is Mutex)
    val name = CoroutineName("waiting room")
    try {
        withContext(name) {
            withTimeout(5) {
                withContext(CoroutineName("child")) { awaitCancellation() }
            }
        }
    } catch (failure: TimeoutCancellationException) {
        println(failure.message)
    }
}
