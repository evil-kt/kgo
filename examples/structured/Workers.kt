import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** A Go caller supplies context.Context as the first argument. */
@Throws(IllegalArgumentException::class, CancellationException::class)
suspend fun sumBatches(input: IntArray, batchSize: Int): Int = coroutineScope {
    require(batchSize > 0) { "batchSize must be positive" }
    val jobs = input.asList().chunked(batchSize).map { batch ->
        async(Dispatchers.Default) {
            batch.asFlow().fold(0) { sum, value ->
                yield()
                sum + value
            }
        }
    }
    jobs.awaitAll().sum()
}

/** A child signals readiness to Go. The caller sees an error after cleanup. */
@Throws(CancellationException::class)
suspend fun waitForStop(): Unit = coroutineScope<Unit> {
    launch {
        try {
            ready()
            awaitCancellation()
        } finally {
            withContext(NonCancellable) {
                yield()
                cleaned()
            }
        }
    }
}
