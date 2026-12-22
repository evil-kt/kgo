import kotlinx.coroutines.*

private fun <X> useOuter(input: X): List<X> {
    fun <T> singleton(element: T) = listOf(element)
    return singleton(input)
}

private suspend fun scenario(): String {
    var calls = 0
    fun <T> echo(value: T): T {
        calls++
        return value
    }
    fun <T> List<T>.tail(): T = last()
    fun <T> duplicate(n: Int, value: T): List<T> =
        if (n <= 0) emptyList() else duplicate(n - 1, value) + value
    fun <X> nested(value: X): X {
        fun <T> returnIt(item: T): T = item
        return returnIt(value)
    }
    suspend fun <T> after(value: T): T {
        yield()
        return echo(value)
    }
    println(echo(9))
    println(echo("hi"))
    println(echo("ok"))
    println(duplicate(3, 4))
    println(duplicate(2, "a").tail())
    println(nested(42L))
    println(nested("nested"))
    println(after("delayed"))
    println(after(17))
    println(calls)
    return useOuter("last").tail()
}

fun main() = runBlocking<Unit> { println(scenario()) }
