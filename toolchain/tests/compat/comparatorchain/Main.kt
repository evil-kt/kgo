private val order = compareBy<String> { it.uppercase() }
    .thenBy { it.lowercase() }
    .thenBy { it }

private fun checkLimits(min: Double, max: Double) {
    val xs = doubleArrayOf(0.0, -0.0)
    println(min + xs.min())
    println(max + xs.max())
}

fun main() {
    println(listOf("b", "a", "A", "B").sortedWith(order))
    println(order.reversed().reversed() === order)
    checkLimits(2.0, 5.0)
}
