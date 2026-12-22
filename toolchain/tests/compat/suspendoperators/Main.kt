import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private class Offset(private val value: Int) {
    suspend operator fun plus(other: Int): Int {
        yield()
        return value + other
    }
    suspend operator fun get(index: Int): Int {
        yield()
        return value * index
    }
    suspend operator fun invoke(x: Int): Int = this + x
}

private fun unitCheck(x: Any?) {
    println(x is Unit)
    println(x is Unit?)
    println((x as? Unit) != null)
    try { println((x as Unit).toString()) } catch (e: Exception) { println("rejected") }
}

fun main() = runBlocking {
    val offset = Offset(10)
    println(offset + 7)
    println(offset[4])
    println(offset(11))
    println(flowOf("a", "b").zip(flowOf(1, 2), String?::plus).toList())
    println(flowOf<String?>(null).combine(flowOf(5), String?::plus).single())
    unitCheck(Unit)
    unitCheck(null)
    unitCheck("no")
}
