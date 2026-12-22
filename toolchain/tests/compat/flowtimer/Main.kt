@file:OptIn(kotlinx.coroutines.FlowPreview::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

fun main() = runBlocking {
    val source = flowOf(1,2,3,4)
    println(source.debounce(10_000).toList())
    println(source.debounce(10.seconds).toList())
    println(source.debounce(0).toList())
    println(source.debounce { if (it % 2 == 0) 0L else 10_000L }.toList())
    println(flowOf<String?>("a",null).debounce(10_000).toList())
    println(source.sample(10.seconds).toList())
    val ready = flow { emit(42); awaitCancellation() }
    println(ready.sample(2).first())
    println(ready.debounce(2.milliseconds).first())
    try { ready.timeout(3.milliseconds).collect { println(it) } }
    catch (e:TimeoutCancellationException) { println("timeout") }
    try { source.sample(0) } catch (e:IllegalArgumentException) { println("sample") }
    try { source.debounce(-1) } catch (e:IllegalArgumentException) { println("debounce") }
    println(coroutineContext.job.children.count())
}
