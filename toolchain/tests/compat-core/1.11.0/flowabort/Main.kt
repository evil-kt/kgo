import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private suspend fun trial(operation: suspend (Flow<Int>) -> Unit) = coroutineScope {
    val log = mutableListOf<String>()
    val input = flow {
        try {
            emit(1)
            emit(2)
            error("no early termination")
        } finally {
            runCatching { yield() }
            log.add("released")
        }
    }
    val task = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            operation(input)
            log.add("returned")
        } catch (error: CancellationException) {
            log.add("cancelled")
        }
    }
    task.cancelAndJoin()
    println(log)
}

fun main() = runBlocking {
    trial { it.first() }
    trial { it.firstOrNull() }
    trial { it.first { n -> n > 0 } }
    trial { it.singleOrNull() }
    trial { it.any { n -> n == 1 } }
    trial { it.all { n -> n > 10 } }
    trial { it.none { n -> n > 0 } }
    trial { it.transformWhile<Int, Int> { value -> emit(value); false }.collect() }
    trial { it.take(1).collect() }
    println(flowOf<Int?>(null, 1).first { it == null })
    println(flowOf(1, 2, 3).first { value -> yield(); value > 1 })
    println(runCatching { flowOf(1, 2).first { it > 5 } }.exceptionOrNull()?.message)
    println(flow<Int> { runCatching { emit(12) } }.first())
    println(flowOf<Int?>(null, 1).firstOrNull())
    println(flowOf<Int?>(null, 1).singleOrNull())
    println(flowOf(7).singleOrNull())
    println(emptyFlow<Int>().any { true })
    println(flowOf(1, 2).any { value -> yield(); value == 2 })
}
