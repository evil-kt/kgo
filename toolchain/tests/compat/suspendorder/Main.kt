import kotlinx.coroutines.*

private class Target(val id: String) {
    fun use(value: Int) = "$id:$value"

    suspend fun suspendUse(value: Int): String {
        yield()
        return use(value)
    }
}

fun main() = runBlocking {
    val order = mutableListOf<String>()
    var selected = Target("A")
    fun receiver(): Target {
        order += "receiver"
        return selected
    }
    suspend fun argument(): Int {
        order += "argument"
        yield()
        selected = Target("B")
        return 12
    }

    println(receiver().use(argument()))
    println(order)
    selected = Target("C")
    println(receiver().suspendUse(argument()))
    println(order)
    selected = Target("D")
    println(selected.suspendUse(argument()))
    selected = Target("E")
    println(selected.use(argument()))

    var normal: (Int) -> String = { "old:$it" }
    var delayed: suspend (Int) -> String = { yield(); "old:$it" }
    suspend fun switch(): Int {
        yield()
        normal = { "replacement:$it" }
        delayed = { "replacement:$it" }
        return 6
    }
    println(normal(switch()))
    normal = { "second:$it" }
    delayed = { yield(); "second:$it" }
    println(delayed(switch()))
    val values = mutableListOf(0)
    fun list(): MutableList<Int> { order += "list"; return values }
    list().add(argument())
    println(order)
    println(values)
    selected = Target("F")
    println(listOf(receiver().id, argument().toString(), selected.id))
    println(order)
}
