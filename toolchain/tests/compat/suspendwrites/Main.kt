import kotlinx.coroutines.*

private class Holder(var value: Int)

fun main() = runBlocking {
    val order = mutableListOf<String>()
    val first = intArrayOf(1, 2, 3)
    val second = intArrayOf(4, 5, 6)
    var array = first
    var i = 0
    fun receiver(): IntArray { order.add("array"); return array }
    fun index(): Int { order.add("index"); return i }
    suspend fun replacement(): Int {
        order.add("argument")
        yield()
        array = second
        i = 2
        return 12
    }
    receiver()[index()] = replacement()
    println(order)
    println(first.contentToString())
    println(second.contentToString())
    array = first
    i = 1
    array[i] = replacement()
    println(first.contentToString())
    println(second.contentToString())
    val cell = Holder(1)
    var current = cell
    fun target(): Holder { order.add("holder"); return current }
    suspend fun change(): Int {
        order.add("change")
        yield()
        current = Holder(2)
        return 3
    }
    target().value = change()
    println(order)
    println(cell.value)
    println(current.value)
    array = first
    i = 0
    receiver()[index()] += replacement()
    println(order)
    println(first.contentToString())
    println(second.contentToString())
}
