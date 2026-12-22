@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlin.coroutines.*

private class Owner(override val coroutineContext: CoroutineContext) : CoroutineScope {
    fun load(id: Int): Deferred<Int> = async { yield(); id * 2 }
}

private class FailureLog(
    val complete: CompletableDeferred<String>
) : AbstractCoroutineContextElement(CoroutineExceptionHandler), CoroutineExceptionHandler {
    override fun handleException(context: CoroutineContext, exception: Throwable) {
        complete.complete(context[CoroutineName]?.name + "/" + exception.message)
    }
}

private fun contextOf(owner: CoroutineScope) = owner.coroutineContext

fun main() = runBlocking {
    val supervisor = SupervisorJob()
    val owner = Owner(coroutineContext + supervisor + CoroutineName("owner"))
    val asScope: CoroutineScope = owner
    println(contextOf(owner)[Job] === supervisor)
    println(asScope.coroutineContext[CoroutineName]?.name)
    val nested = asScope + CoroutineName("other")
    println(nested.async { currentCoroutineContext()[CoroutineName]?.name }.await())
    println(owner.load(8).await())
    val handle: CompletableDeferred<String> = CompletableDeferred()
    val failing = owner.launch(FailureLog(handle)) { error("broken") }
    failing.join()
    println(withTimeoutOrNull(3000) { handle.await() })
    println(supervisor.isActive)

    val child = owner.async(start = CoroutineStart.UNDISPATCHED) { awaitCancellation() }
    val cancellation = CancellationException("child")
    owner.coroutineContext.cancelChildren(cancellation)
    child.join()
    println(child.getCompletionExceptionOrNull() === cancellation)
    println(child.getCancellationException() === cancellation)
    println(supervisor.isActive)

    val done = CompletableDeferred<String?>()
    println(runCatching { done.getCompletionExceptionOrNull() }.isFailure)
    println(done.completeWith(Result.success(null)))
    println(done.await())
    println(done.getCompletionExceptionOrNull())
    val root = IllegalArgumentException("cause")
    val failed = CompletableDeferred<Int>()
    println(failed.completeWith(Result.failure(root)))
    println(failed.getCompletionExceptionOrNull() === root)
    println(failed.completeWith(Result.success(1)))

    val cancelled = Job()
    val reason = CancellationException("requested", root)
    cancelled.cancel(reason)
    println(runCatching { cancelled.ensureActive() }.exceptionOrNull() === reason)
    owner.cancel("bye",root)
    supervisor.join()
    println(owner.isActive)
    println(supervisor.getCancellationException().message)
    println(supervisor.getCancellationException().cause === root)
    println(GlobalScope.coroutineContext === EmptyCoroutineContext)
    println(GlobalScope.newCoroutineContext(EmptyCoroutineContext)[ContinuationInterceptor] === Dispatchers.Default)
    val independent = GlobalScope.async { yield(); currentCoroutineContext()[Job]?.parent == null }
    println(independent.await())
}
