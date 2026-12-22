import kotlinx.coroutines.*

private suspend fun waitForSignal(handler: CompletionHandler): Int =
    suspendCancellableCoroutine { registration ->
        registration.invokeOnCancellation(handler = handler)
    }

fun main() = runBlocking {
    val value = CoroutineName("parser")
    println(value.toString())
    println(Dispatchers.Default.toString())
    println(Dispatchers.IO.toString())
    println(Dispatchers.Unconfined.toString())
    val reason: CancellationException = CancellationException("closed")
    val results = mutableListOf<String>()
    val handler: CompletionHandler = { cause ->
        results.add(cause?.message ?: "complete")
    }
    val child = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            waitForSignal(handler)
        } catch (cause: CancellationException) {
            results.add("caught " + cause.message)
        }
    }
    child.invokeOnCompletion(handler = handler)
    child.cancel(reason)
    child.join()
    println(results)
    val job = Job()
    job.invokeOnCompletion(handler = handler)
    job.complete()
    println(results)
}
