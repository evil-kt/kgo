import kotlinx.coroutines.*
import kotlin.coroutines.*

fun main() = runBlocking(CoroutineName("root")) {
    val parent = coroutineContext.job
    println(coroutineContext[CoroutineName]?.name)
    val ready = CompletableDeferred<Int>()
    val worker = async(Dispatchers.Default + CoroutineName("worker")) {
        val current = currentCoroutineContext()
        println(current[CoroutineName]?.name)
        println(current[Job]?.isActive)
        ready.complete(40)
        yield()
        2
    }
    println(ready.await() + worker.await())
    println(ready.complete(9))
    println(parent.isActive)
    println(withContext(CoroutineName("inside")) {
        delay(1)
        currentCoroutineContext()[CoroutineName]?.name
    })
    println(coroutineContext[CoroutineName]?.name)
    val manual=Job()
    println(manual.complete())
    manual.join()
    println(manual.isCompleted)
}
