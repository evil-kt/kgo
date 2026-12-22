import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private suspend fun inspect(flow: Flow<*>) {
    flow.collect()
    val list = mutableListOf<Any?>()
    flow.collect { item -> yield(); list.add(item) }
    println(list)
    println(flow.firstOrNull())
    println(flow.first { it != null })
    println(flow.lastOrNull())
    println(flow.singleOrNull())
    println(flow.count())
}

fun main() = runBlocking {
    inspect(flowOf(7, 8, 9))
    inspect(flowOf(null, "ok", null))
    inspect(flowOf("a" to "b"))
    var runs = 0
    val input: Flow<*> = flow {
        runs++
        emit(1)
        yield()
        emit(2)
    }
    input.collect()
    println(runs)
    println(input.take(1).toList())
    println(runs)
}
