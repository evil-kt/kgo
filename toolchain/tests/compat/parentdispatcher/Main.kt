import kotlinx.coroutines.*

fun main() = runBlocking {
    val delayed = async(start = CoroutineStart.LAZY) { error("must not run") }
    delayed.cancel()
    println(!delayed.isActive && delayed.isCompleted && delayed.isCancelled)
    println(delayed.start())
    val events = mutableListOf<String>()
    val parent = SupervisorJob()
    val first = launch(parent + CoroutineName("a")) {
        events.add("first")
        yield()
        events.add("last")
    }
    val second = launch(parent + CoroutineName("b")) {
        events.add("second")
    }
    events.add("scheduled")
    joinAll(first, second)
    println(events)
    parent.complete()
    parent.join()
    val job = Job()
    job.cancel()
    println(job.isCancelled && job.isCompleted)
    val dormant = launch(job, start = CoroutineStart.LAZY) { error("cancelled") }
    println(dormant.isCancelled && dormant.isCompleted)
    println(dormant.start())
}
