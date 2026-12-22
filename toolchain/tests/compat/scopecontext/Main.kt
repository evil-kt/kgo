import kotlin.coroutines.*
import kotlinx.coroutines.*

private class Explicit(override val coroutineContext: CoroutineContext) : CoroutineScope

private suspend fun checkScope(scope: CoroutineScope, job: Job) {
    println(scope.coroutineContext[ContinuationInterceptor] == null)
    println(scope.coroutineContext[CoroutineName] == null)
    println(scope.coroutineContext.job === job)
    val value = scope.async {
        val ctx = currentCoroutineContext()
        listOf(ctx[ContinuationInterceptor] === Dispatchers.Default, ctx[CoroutineName] == null, ctx.job !== job)
    }
    println(value.await())
    scope.launch(Dispatchers.Default) {
        println(currentCoroutineContext()[ContinuationInterceptor] === Dispatchers.Default)
    }.join()
}

fun main() = runBlocking(CoroutineName("main")) {
    val original = coroutineContext
    val removed = original.minusKey(CoroutineName).minusKey(ContinuationInterceptor)
    checkScope(CoroutineScope(removed), original.job)
    checkScope(Explicit(removed), original.job)
    val named = CoroutineScope(original.minusKey(ContinuationInterceptor))
    println(named.coroutineContext[CoroutineName]?.name)
    println(named.async { currentCoroutineContext()[CoroutineName]?.name }.await())
    val ready = CompletableDeferred<Unit>()
    val separate = Job()
    val owner = CoroutineScope(CoroutineName("parent") + separate)
    val child = owner.launch {
        ready.complete(Unit)
        awaitCancellation()
    }
    ready.await()
    separate.cancelAndJoin()
    println(child.isCancelled)
    println(original.job.isActive)
}
