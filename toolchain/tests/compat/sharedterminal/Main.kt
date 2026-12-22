@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private class CountingFlow : AbstractFlow<Int>() {
    override suspend fun collectSafely(collector: FlowCollector<Int>) {
        collector.emit(1)
        yield()
        collector.emit(2)
    }
}

private suspend fun pull(flow: AbstractFlow<Int>, sink: FlowCollector<Int>) {
    flow.collectSafely(sink)
}

private suspend fun capture(flow: SharedFlow<Int>, sink: FlowCollector<Int>): Nothing =
    flow.collect(sink)

private suspend fun captureList(flow: SharedFlow<Int>, list: MutableList<Int>): Nothing =
    flow.toList(list)

private suspend fun captureSet(flow: SharedFlow<Int>, set: MutableSet<Int>): Nothing =
    flow.toSet(set)

private fun key(value: AbstractCoroutineContextElement) = value.key == CoroutineName

fun main() = runBlocking {
    val name = CoroutineName("outer")
    val alias = name.copy()
    val other = name.copy(name = "inner")
    val (label) = other
    println(listOf(alias == name, alias !== name, alias.hashCode() == name.hashCode(), key(name)))
    println(label + "/" + other.toString())
    println(withContext(other) { currentCoroutineContext()[CoroutineName] == other })
    val values = mutableListOf<Int>()
    val receiver = FlowCollector<Number> { values.add(it.toInt()) }
    pull(CountingFlow(), receiver)
    println(values)
    val erased: AbstractFlow<*> = CountingFlow()
    val objects = mutableListOf<Any?>()
    erased.collectSafely(FlowCollector<Any?> { objects.add(it) })
    println(objects)
    val observing = FlowCollector<String> { println("item=" + it) }
    val raw = flow<String> {
        println(this === observing)
        yield()
        emit("text")
    } as AbstractFlow<String>
    raw.collectSafely(observing)
    raw.collect(observing)

    val shared = MutableSharedFlow<Int>(3)
    shared.emit(4)
    shared.emit(5)
    shared.emit(4)
    val list = mutableListOf(-1)
    val set = mutableSetOf(-1)
    val observer = launch(start = CoroutineStart.UNDISPATCHED) { capture(shared, receiver) }
    val first = launch(start = CoroutineStart.UNDISPATCHED) { captureList(shared, list) }
    val second = launch(start = CoroutineStart.UNDISPATCHED) { captureSet(shared, set) }
    println(shared.subscriptionCount.value)
    println(values)
    println(list)
    println(set)
    observer.cancelAndJoin()
    first.cancelAndJoin()
    second.cancelAndJoin()
    println(shared.subscriptionCount.value)
}
