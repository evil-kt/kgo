import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*

data class Owner(val label:String)

fun main() = runBlocking {
    val a = Owner("x")
    val b = Owner("x")
    println(a==b)
    println(a===b)
    val lock = Mutex()
    lock.lock(a)
    println(lock.holdsLock(a))
    println(lock.holdsLock(b))
    println(lock.tryLock(b))
    try { lock.tryLock(a) } catch (e: IllegalStateException) { println("same owner") }
    try { lock.unlock(b) } catch (e: IllegalStateException) { println("wrong owner") }
    lock.unlock(a)
    println(lock.withLock(b){lock.holdsLock(b)})
    val other = Any()
    println(lock.tryLock(other))
    println(lock.holdsLock(other))
    lock.unlock()
    println(lock.isLocked)
}
