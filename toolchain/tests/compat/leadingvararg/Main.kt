private fun mutate(vararg elements: Int, apply: (Int) -> Int): List<Int> {
    if (elements.isNotEmpty()) elements[0] = apply(elements[0])
    return elements.toList()
}

private fun <T, U> applyAll(vararg values: T, convert: (T) -> U): List<U> =
    values.map(convert)

fun main() {
    val input = intArrayOf(1, 2, 3)
    println(mutate(*input) { it + 4 })
    println(input.joinToString())
    println(mutate(1, *input, 6) { it * 10 })
    println(mutate { it })
    println(applyAll("a", "bb", "ccc") { it.length })
    fun <T> describe(vararg values: T, block: Array<out T>.() -> String) = values.block()
    println(describe(6, 7) { joinToString() })
    println(describe("b", "a") { reversed().joinToString() })
    val items = arrayOf("x", "y")
    val same = items as Array<out String>
    println(items === same)
    val indices = input.indices
    println(indices.minByOrNull { -input[it] })
    println(items.indices.toList())
    val cyclic = arrayOfNulls<Any>(2)
    cyclic[0] = cyclic
    println(cyclic.toString().isNotEmpty())
    println(cyclic.contentToString().isNotEmpty())
    println(cyclic.contentDeepToString())
}
