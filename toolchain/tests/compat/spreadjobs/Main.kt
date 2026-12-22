import kotlinx.coroutines.*
fun main() = runBlocking {
    val d = arrayOf(async { yield(); 2 }, async { delay(1); 3 })
    val before = async { 1 }
    val after = async { 4 }
    println(awaitAll(before, *d, after))
    val jobs: Array<Job> = arrayOf(before, after)
    joinAll(*jobs)
    println(jobs.all { it.isCompleted })
    val unit = CompletableDeferred<Unit>()
    val result = async { unit.await(); 6 }
    unit.complete(Unit)
    println(awaitAll(*arrayOf(result)))
}
