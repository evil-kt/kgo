private class Recursion {
    fun <T> step(item: T, rest: Boolean, seen: List<T?> = listOf(null, item)) {
        println(seen)
        if (rest) {
            step(7, false)
            step("ok", false)
            step(true, false)
        }
    }
}

private fun <A, B> rotate(a: A, b: B, n: Int): String {
    val values: List<A?> = listOf(a, null)
    return if (n == 0) "$values/$b" else rotate(b, a, n - 1)
}

fun main() {
    Recursion().step("start", true)
    println(rotate(4, false, 5))
    fun <T> forward(x: T, n: Int): String =
        if (n == 0) x.toString() else forward("changed", n - 1)
    println(forward(13, 2))
    fun <A, B> swap(a: A, b: B, n: Int): String =
        if (n == 0) "$a/$b" else swap(b, a, n - 1)
    println(swap(13, "pair", 3))
}
