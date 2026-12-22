@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlin.coroutines.*
import kotlinx.coroutines.*

fun main() = runBlocking {
    val parent = currentCoroutineContext().job
    val loop = currentCoroutineContext()[ContinuationInterceptor]
    val result = CompletableDeferred<Int>()
    launch { println("outer launch"); yield(); result.complete(42) }
    println("before")
    val answer = runBlocking {
        println("inner")
        println(currentCoroutineContext().job.parent == null)
        println(currentCoroutineContext()[ContinuationInterceptor] === loop)
        withTimeoutOrNull(5000) { result.await() }
    }
    println(answer)
    runBlocking(coroutineContext) {
        println(currentCoroutineContext().job.parent === parent)
        launch { yield(); println("grandchild") }
        println("explicit")
    }
    println("after")
    println(parent.children.none())
}
