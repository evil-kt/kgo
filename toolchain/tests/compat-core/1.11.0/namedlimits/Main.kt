import kotlinx.coroutines.*
import kotlin.coroutines.*

fun main() = runBlocking<Unit> {
    val queue = Dispatchers.Default.limitedParallelism(1, name = "serial")
    val other = queue.limitedParallelism(1, "nested")
    println(queue.toString())
    println(other.toString())
    println(withContext(other) {
        yield()
        currentCoroutineContext()[ContinuationInterceptor] === other
    })
    var n = 0
    coroutineScope {
        repeat(20) {
            launch(queue) {
                repeat(200) {
                    n++
                    if (it % 20 == 0) yield()
                }
            }
        }
    }
    println(n)
    try {
        Dispatchers.Default.limitedParallelism(0, "invalid")
    } catch (failure: IllegalArgumentException) {
        println("rejected")
    }
}
