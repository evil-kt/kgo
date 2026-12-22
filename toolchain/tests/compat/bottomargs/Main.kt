import kotlinx.coroutines.*

private val events = mutableListOf<String>()
private fun step(name: String): String { events.add(name); return name }
private fun abort(): Nothing { events.add("stop"); error("stopped") }
private suspend fun abortLater(): Nothing { yield(); abort() }
private fun merge(a: String, b: String, c: String): String = a + b + c

fun main() = runBlocking<Unit> {
    val result = runCatching { merge(step("a"), abort(), step("c")) }
    val other = runCatching { merge(step("a"), abortLater(), step("c")) }
    println(result.exceptionOrNull()?.message)
    println(other.exceptionOrNull()?.message)
    println(events)
    val original: Result<Int> = Result.success(42)
    val wide: Result<Any> = original
    println(wide == original)
    println(wide.hashCode() == original.hashCode())
    val cause = IllegalStateException("x")
    val a: Result<Any> = Result.success(cause)
    val b: Result<Any> = Result.failure(cause)
    println(a != b)
    println(b == Result.failure<Any>(cause))
}
