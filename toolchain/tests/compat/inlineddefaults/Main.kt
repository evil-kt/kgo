private var created = 0

private inline fun <T> fresh(value: T): MutableList<T> {
    created++
    return mutableListOf(value)
}

private class Bag<T>(val name: T, val items: MutableList<T> = fresh(name)) {
    fun append(value: T, extras: List<T> = listOf(value)) {
        items.addAll(extras)
    }
}

private fun <T> suffix(item: T, list: MutableList<T> = run {
    val initial = fresh(item)
    initial.add(item)
    initial
}): List<T> {
    list.add(item)
    return list
}

private fun score(n: Int, transform: Int = run {
    if (n < 0) return@run -n
    n * 2
}): Int = transform + n

fun main() {
    val first = Bag("a")
    val next = Bag("b")
    first.append("one")
    next.append("two", listOf("x"))
    println(first.items)
    println(next.items)
    println(suffix(4))
    println(suffix(7, mutableListOf()))
    println(score(-2))
    println(score(3))
    println(created)
}
