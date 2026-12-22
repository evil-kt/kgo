import kotlinx.coroutines.*
fun main()=runBlocking {
    val cleanup=CompletableDeferred<Int>()
    val scope=CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val job=scope.launch {
        try { cleanup.complete(3); awaitCancellation() }
        finally { withContext(NonCancellable){ delay(1);println("clean") } }
    }
    println(cleanup.await())
    scope.cancel()
    job.join()
    println(job.isCancelled)
    val value=CompletableDeferred<String>()
    val producer=launch { yield();value.complete("ok") }
    producer.invokeOnCompletion { println(it==null) }
    producer.join()
    println(value.await())
}
