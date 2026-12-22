import kotlinx.coroutines.*

private fun locate(items: List<String>): Int {
    for (i in items.indices) {
        if (items[i].isEmpty()) continue
        return i
    }
    return -1
}

private suspend fun accepted(value: Int): Boolean {
    yield()
    return value > 0
}

private suspend fun find(rows: List<List<Int>>): Int {
    outer@ for (r in rows.indices) {
        for (c in rows[r].indices) {
            val value = rows[r][c]
            if (value < 0) break@outer
            if (!accepted(value)) continue@outer
            return r * 10 + c
        }
    }
    return -1
}

private suspend fun high(): Long {
    for (i in Long.MAX_VALUE - 2..Long.MAX_VALUE) {
        yield()
        if (i < Long.MAX_VALUE) continue
        return i
    }
    return -1L
}

private suspend fun count(n: Int): Int {
    var total = 0
    for (i in n downTo 0 step 2) {
        yield()
        if (i < 3) break
        total += i
        continue
    }
    return total
}

private fun requirePositive(values: IntArray) {
    for (i in values.indices) {
        if (values[i] > 0) continue
        error("negative $i")
    }
}

fun main() = runBlocking {
    println(locate(listOf("", "", "ok")))
    println(locate(emptyList()))
    println(find(listOf(listOf(0, 1), listOf(2))))
    println(find(listOf(listOf(-1), listOf(2))))
    println(high())
    println(count(12))
    println(runCatching { requirePositive(intArrayOf(1, -1)) }.exceptionOrNull()?.message)
}
