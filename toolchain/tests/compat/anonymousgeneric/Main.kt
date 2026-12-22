@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

interface Reader<T> { fun read(): T }

private fun <V> captured(value: V): Reader<V> = object : Reader<V> {
    override fun read(): V = value
}

private fun <V> two(first: V, second: V): Flow<V> = object : AbstractFlow<V>() {
    override suspend fun collectSafely(collector: FlowCollector<V>) {
        collector.emit(first)
        yield()
        collector.emit(second)
    }
}
fun main() = runBlocking {
    println(captured("generic").read())
    println(captured(42).read())
    println(two(1, 2).toList())
    println(two("a", "b").toList())
}
