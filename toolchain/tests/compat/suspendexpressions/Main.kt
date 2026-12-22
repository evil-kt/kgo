import kotlinx.coroutines.*

private class Numbers(val base: Int) {
    suspend operator fun get(a: Int, b: Int): Int {
        yield()
        return base + 10 * a + b
    }
    fun add(a: Int, b: Int) = base + a + b
}

private class Recorder {
    val steps = mutableListOf<String>()

    fun now(label: String, value: Int): Int {
        steps.add(label)
        return value
    }

    suspend fun later(label: String, value: Int): Int {
        steps.add("before-$label")
        yield()
        steps.add("after-$label")
        if (value < 0) throw IllegalArgumentException(label)
        return value
    }

    fun numbers(base: Int) = Numbers(now("receiver", base))
    fun missing(): Numbers? { steps.add("null"); return null }
    fun unavailable(): Numbers { steps.add("error"); error("receiver") }
}

fun main() = runBlocking {
    val r = Recorder()
    println(r.numbers(100)[r.later("a", 2), r.later("b", 3)])
    println(r.numbers(20).add(b = r.now("named", 3), a = r.later("named-a", 9)))
    println(r.missing()?.add(r.later("unreachable", 1), 9))
    println(r.steps)
    r.steps.clear()
    try {
        r.unavailable().add(1, r.later("unreachable", 3))
    } catch (e: IllegalStateException) {
        println(e.message)
    }
    try {
        r.numbers(5).add(r.now("left", 2), r.later("failed", -1))
    } catch (e: IllegalArgumentException) {
        println(e.message)
    } finally {
        r.later("finally", 1)
    }
    println(r.steps)
    r.steps.clear()
    val values = intArrayOf(10, 20, 30)
    values[r.later("subscript", 1)] = r.now("rhs", 7)
    println(values.contentToString())
    values[r.later("index", 0)] = r.later("write", 8)
    println(values.contentToString())
    println(r.steps)
    r.steps.clear()
    println(when (r.later("subject", 1)) {
        r.later("first", 2) -> "a"
        r.later("second", 1) -> "b"
        else -> "c"
    })
    println(r.now("test", 0) != 0 && r.later("unreachable", 9) == 9)
    println(r.now("test", 0) != 0 || r.later("logical", 9) == 9)
    println(r.steps)
    r.steps.clear()
    val byKey = mapOf(r.now("first", 1) to r.later("value1", 13),
        r.later("key2", 2) to r.now("last", 21))
    println(byKey)
    println(r.steps)
}
