@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@file:Suppress("UNCHECKED_CAST")

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.reflect.*

private class Counted : Flow<Int> {
    var calls = 0
    override suspend fun collect(collector: FlowCollector<Int>) {
        calls++
        collector.emit(1)
        yield()
        collector.emit(2)
    }
}

private class Letters : AbstractFlow<String>() {
    override suspend fun collectSafely(collector: FlowCollector<String>) {
        collector.emit("ok")
    }
}

private fun widen(value: Flow<Int>): Flow<Any> = value

private suspend fun inspect(value: Any) {
    println(value is Flow<*>)
    println(value is SharedFlow<*>)
    println(value is StateFlow<*>)
    println(value is MutableStateFlow<*>)
    println(value is AbstractFlow<*>)
    if (value is Flow<*>) println(value.take(1).toList())
}

fun main() = runBlocking {
    val source = Counted()
    val values: Flow<Int> = source
    val raw: Any = widen(values)
    println(values === source)
    println(raw === source)
    println(Flow::class.isInstance(source))
    println(Flow::class.cast(source) === source)
    println(source.calls)
    inspect(source)
    inspect(raw)
    println((raw as? Flow<Int>)?.toList())
    println(source.calls)
    val letters = Letters()
    inspect(letters)
    println((letters as Any as Flow<*>).toList())
    val state = MutableStateFlow(5)
    val widened: Flow<Any> = widen(state)
    inspect(widened)
    println(state === widened)
    println((widened as Any as StateFlow<Int>).value)
    val readOnly = state.asStateFlow()
    val base: Flow<Int> = readOnly
    inspect(base)
    println(base === readOnly)
    println((base as? MutableStateFlow<Int>) == null)
    val cold = flow { emit(4) }
    val copy: Flow<Int> = cold
    println(copy === cold)
    println(copy == cold)
    println((cold as Any as Flow<*>).first())
    println(listOf(values, cold).asFlow().flattenConcat().toList())
}
