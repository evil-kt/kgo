private fun checkOrder(a: String, b: String) {
    val comparison = a.compareTo(b)
    println(listOf(comparison < 0, a.compareTo(b) < 0, a < b, a <= b, a > b, a >= b))
    val items = listOf(b, a)
    println(items.minOrNull() == items.sorted().first())
    println(items.maxOrNull() == items.sorted().last())
}

fun main() {
    checkOrder("😀", "\uE000")
    checkOrder("\uE000", "😀")
    checkOrder("a\uD800", "a\uE000")
    checkOrder("é", "中")
    checkOrder("😀", "😀")
}
