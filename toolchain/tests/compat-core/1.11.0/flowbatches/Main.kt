@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val values = flowOf<Int?>(null, 2, 2, 3, null)
    val chunked = values.chunked(2)
    val first = chunked.toList()
    val again = chunked.toList()
    println(first)
    println(first == again)
    println(first[0] !== again[0] && first[0] !== first[1])
    println(emptyFlow<Int>().chunked(Int.MAX_VALUE).toList())
    println(values.chunked(4096).toList())
    var emitted = 0
    var cleaned = false
    val source = flow {
        try {
            while (true) emit(++emitted)
        } finally {
            cleaned = true
        }
    }
    println(source.chunked(2).take(2).toList())
    println(listOf(emitted, cleaned))
    val log = mutableListOf<List<Int>>()
    try {
        flow {
            emit(1)
            emit(2)
            emit(3)
            error("fail")
        }.chunked(2).collect { log.add(it) }
    } catch (error: IllegalStateException) {
        println(log)
    }
    println(values.any { yield(); it == null })
    println(values.all { yield(); it == null || it > 0 })
    println(values.none { yield(); it == 99 })

    val events = mutableListOf<String>()
    val map = values.associateBy({
        events.add("k" + it)
        yield()
        it
    }, {
        events.add("v" + it)
        yield()
        it ?: -1
    })
    println(map)
    println(events)
    val groups = linkedMapOf<String, MutableList<Int?>>("even" to mutableListOf(0))
    val result = values.groupByTo(groups) {
        yield()
        if (it == null) "nil" else if (it % 2 == 0) "even" else "odd"
    }
    println(groups === result)
    println(result)
    val target = linkedMapOf<Any?, Any?>()
    println(flowOf("a", "bb").associateWithTo(target) { yield(); it.length } === target)
    println(target)
    val channel = Channel<Int>(Channel.UNLIMITED)
    channel.send(4)
    channel.send(5)
    channel.close()
    val destination = mutableListOf(3)
    println(channel.consumeTo(destination) === destination)
    println(destination)
}
