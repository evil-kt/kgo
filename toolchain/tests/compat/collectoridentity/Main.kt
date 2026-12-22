@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
@file:Suppress("UNCHECKED_CAST")
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.reflect.*

private class Record : FlowCollector<Number> {
    val items = mutableListOf<Int>()
    override suspend fun emit(value: Number) {
        yield()
        items.add(value.toInt())
    }
}

private class Observe(private val expected: Any) : Flow<Int> {
    override suspend fun collect(collector: FlowCollector<Int>) {
        println(expected === collector)
        collector.emit(17)
        collector.emit(25)
    }
}

private fun erase(value: FlowCollector<Int>): Any = value
private suspend fun consume(flow: Flow<Int>, sink: FlowCollector<Int>) { flow.collect(sink) }

fun main() = runBlocking {
    val record = Record()
    val collector: FlowCollector<Int> = record
    val raw: Any = erase(collector)
    println(raw === record)
    println(raw is FlowCollector<*>)
    println(FlowCollector::class.isInstance(raw))
    println(FlowCollector::class.cast(raw) === record)
    (raw as FlowCollector<Int>).emit(3)
    consume(Observe(record), collector)
    println(record.items)
    val lambda = FlowCollector<Int> { x -> yield(); record.emit(x) }
    val any: Any = lambda
    println(any is FlowCollector<*>)
    println(lambda === any)
    consume(Observe(lambda), lambda)
    println(record.items)
    val counter = MutableStateFlow(0)
    val sink: FlowCollector<Int> = counter
    println(sink === counter)
    println(erase(sink) is MutableStateFlow<*>)
    sink.emit(5)
    println(counter.value)
    flowOf(6, 7).collect(sink)
    println(counter.value)
    val items = mutableListOf<Any?>()
    val nullable: FlowCollector<Any?> = FlowCollector { items.add(it) }
    val projected: FlowCollector<String?> = nullable
    projected.emit(null)
    projected.emit("str")
    println(items)
    println(projected === nullable)
}
