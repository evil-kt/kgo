import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

suspend fun doubled(flow: Flow<Int>): List<Int> = flow.take(3).map { it*2 }.toList()

fun main() = runBlocking {
    val counter = MutableStateFlow(1)
    val view = counter.asStateFlow()
    println(view.value)
    println(counter.subscriptionCount.value)
    val a = async(start=CoroutineStart.UNDISPATCHED) { doubled(view) }
    val b = async(start=CoroutineStart.UNDISPATCHED) { counter.take(3).toList() }
    println(counter.subscriptionCount.value)
    counter.value = 1
    counter.update { it+1 }
    yield()
    println(counter.compareAndSet(1,9))
    println(counter.getAndUpdate { it+1 })
    println(a.await())
    println(b.await())
    println(counter.subscriptionCount.value)
    println(counter.updateAndGet { it*3 })
    println(view.replayCache)
    println(view.first())
    val text = MutableStateFlow<String?>(null)
    println(text.value)
    println(text.compareAndSet(null,"ready"))
    println(text.value)
    val latest = MutableStateFlow(0)
    val result = async(start=CoroutineStart.UNDISPATCHED) { latest.take(2).toList() }
    repeat(100){latest.value=it}
    println(result.await())
}
