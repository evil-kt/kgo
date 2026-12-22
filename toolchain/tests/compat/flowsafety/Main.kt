@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.*

fun main() = runBlocking {
    val ok = flow {
        coroutineScope { yield(); emit(1) }
        withTimeout(5000) { emit(2) }
    }
    println(ok.toList())
    try {
        flow {
            withContext(CoroutineName("foreign")) { emit(1) }
        }.collect()
    } catch (e: IllegalStateException) { println("wrong context") }
    try {
        flow {
            coroutineScope { launch { emit(2) } }
        }.collect()
    } catch (e: IllegalStateException) { println("different coroutine") }
    try {
        flow {
            try { emit(1) } catch (e: IllegalArgumentException) { emit(2) }
        }.collect { yield(); if (it == 1) throw IllegalArgumentException("sink") }
    } catch (e: IllegalStateException) { println("transparency") }
    try {
        callbackFlow<Int> { yield() }.collect()
    } catch (e: IllegalStateException) { println("leak rejected") }
    println(callbackFlow<Int> { send(9); close() }.toList())
    val failure = IllegalStateException("origin")
    val boom = flow<Int> { throw failure }
    try {
        boom.onCompletion { emit(4) }.collect { println("unexpected") }
    } catch (e: IllegalStateException) { println(e === failure) }
    try {
        boom.onCompletion { throw IllegalArgumentException("later") }.collect()
    } catch (e: IllegalArgumentException) {
        println(e.message)
        println(e.suppressedExceptions.single() === failure)
    }
    println(currentCoroutineContext().job.children.count())
}
