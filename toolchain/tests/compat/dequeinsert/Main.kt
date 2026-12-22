fun main() {
    val d = ArrayDeque<Int>(6)
    d.addAll(listOf(1,2,3,4,5,6))
    repeat(3) { d.removeFirst() }
    d.addAll(listOf(7, 8))
    d.addAll(1, listOf(41, 42, 43))
    println(d.toList())
    d.addAll(d.size - 1, listOf(71, 72, 73))
    println(d.toList())
    val view = d.subList(1, 4)
    view.clear()
    println(d.toList())
    d.removeAt(0)
    d.addAll(0, listOf(0, 1))
    println(d.toList())
    println(d.removeFirst())
    println(d.removeLast())
    println(d.asReversed())
}
