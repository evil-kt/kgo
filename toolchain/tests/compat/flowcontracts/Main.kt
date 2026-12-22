@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private class Values : Flow<Int> {
    override suspend fun collect(collector: FlowCollector<Int>) {
        collector.emit(3)
        yield()
        collector.emit(7)
    }
}
private class Checked : AbstractFlow<Int>() {
    override suspend fun collectSafely(collector: FlowCollector<Int>) {
        yield()
        collector.emit(8)
    }
}
private class Sink : FlowCollector<Number> {
    val values = mutableListOf<Int>()
    override suspend fun emit(value: Number) {
        yield()
        values.add(value.toInt())
    }
}
private suspend fun read(source: Flow<Int>, sink: FlowCollector<Int>) {
    source.collect(sink)
}

fun main() = runBlocking {
    val values: Flow<Int> = Values()
    val target = Sink()
    read(values, target)
    read(Checked(), target)
    println(target.values)
    val collector = FlowCollector<Int> { item ->
        yield()
        target.emit(item + 1)
    }
    values.collect(collector)
    println(target.values)
    println(values.withIndex().map { it.index to it.value }.toList())
    val mixed: Flow<Any?> = flowOf(1, "a", null, "b")
    println(mixed.filterIsInstance(String::class).toList())
    val producer: () -> Int = { 21 }
    val sleeping: suspend () -> Int = { yield(); 42 }
    println(producer.asFlow().single())
    println(sleeping.asFlow().single())
    println(flowOf(value = 23).first())
    val widened: Flow<Number> = values
    println(widened.map { it.toInt() }.toList())
    val reduced: Number = values.reduce<Number, Int> { a, b -> yield(); a.toInt() + b }
    println(reduced)
}
