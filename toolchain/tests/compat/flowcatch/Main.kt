import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    var attempts=0
    val sequence = flow {
        attempts++
        emit(attempts)
        yield()
        if (attempts<3) throw IllegalStateException("attempt")
        emit(42)
    }
    println(sequence.retry(2) { yield(); it is IllegalStateException }.toList())
    println(attempts)
    val failing = flow<Int> { emit(1);yield();throw IllegalArgumentException("upstream") }
    println(failing.onCompletion { println(it?.message) }.catch { emit(9) }.toList())
    println(failing.catch { println("unexpected") }.first())
    try {
        flowOf("one","two").catch { println("caught downstream") }.collect {
            yield()
            if(it=="two")throw IllegalStateException("downstream")
        }
    } catch(e: IllegalStateException){ println(e.message) }
    var runs = 0
    try {
        flowOf(1).retryWhen { _,_ -> runs++; runs<2 }.collect { throw IllegalArgumentException("sink") }
    } catch(e:IllegalArgumentException){println(e.message)}
    println(runs)
    println(flow<Int>{throw IllegalStateException("fail")}.retryWhen { _,attempt ->
        emit(attempt.toInt())
        attempt<2
    }.catch{ emit(3) }.toList())
}
