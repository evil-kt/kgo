import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val a = flowOf(1)
    val b = flowOf("b")
    val c = flowOf<Int?>(null)
    val d = flowOf(7L)
    val e = flowOf(true)
    println(combine(a, b, c) { x, y, z -> yield(); "$x|$y|$z" }.toList())
    println(combine(a, b, c, d) { x, y, z, q -> "$x|$y|$z|$q" }.toList())
    println(combine(a, b, c, d, e) { x, y, z, q, r -> "$x|$y|$z|$q|$r" }.toList())
    println(combineTransform(a, b, c) { x, y, z -> emit("$x$y$z"); emit("done") }.toList())
    println(combineTransform(a, b, c, d) { x, y, z, q -> emit("$x$y$z$q") }.toList())
    println(combineTransform(a, b, c, d, e) { x, y, z, q, r ->
        emit("$x$y$z$q$r"); yield(); emit("$r$q")
    }.toList())

    val source = listOf(flowOf(2), flowOf(4), flowOf(8))
    println(combine(source) { values -> yield(); values.sum() }.toList())
    println(combineTransform(source) { values -> emit(values.sum()); emit(values.size) }.toList())
    val spread = source.toTypedArray()
    println(combine(*spread) { values -> values.contentToString() }.toList())
    println(combineTransform(*spread) { values -> emit(values.sum()) }.toList())
    println(combine(emptyList<Flow<Int>>()) { it.size }.toList())
    println(combine(a, emptyFlow<Int>(), a) { u, v, w -> u + v + w }.toList())

    val many = (1..70).map { flowOf(it) }
    println(combine(many) { values -> values.sum() }.single())
    val permission = CompletableDeferred<Unit>()
    val upstream = flow {
        emit(1)
        permission.await()
        emit(3)
    }
    val snapshots = mutableListOf<Array<Int>>()
    combine(listOf(upstream, flowOf(10))) { values ->
        snapshots.add(values)
        if (values[0] == 1) {
            values[1] = 55
            permission.complete(Unit)
        }
        values.sum()
    }.collect { println(it) }
    println(snapshots[0] === snapshots[1])
    println(snapshots.map { it.contentToString() })

    var cleanups = 0
    val holding = flow {
        try {
            emit(5)
            awaitCancellation()
        } finally {
            cleanups++
        }
    }
    println(combine(listOf(holding, holding, holding)) { it.sum() }.first())
    println(cleanups)
    val failure = IllegalArgumentException("upstream")
    try {
        combine(listOf(holding, flow<Int> { yield(); throw failure })) { it.sum() }.collect()
    } catch (err: IllegalArgumentException) {
        println(err === failure)
    }
    println(cleanups)
}
