private fun edit(items: AbstractMutableList<Int>) {
    val first = items.subList(1, items.size - 1)
    val second = first.asReversed().subList(1, 3)
    println(second)
    second.clear()
    println(first)
    println(items)
    first.add(0, 42)
}

private class Values : AbstractList<Int>() {
    override val size get() = 3
    override fun get(index: Int) = index * 10
    fun copy() = toArray()
    fun copyInto(dest: Array<Int?>) = toArray(dest)
}
fun main() {
    val ring = ArrayDeque<Int>(8)
    for (v in 1..8) ring.addLast(v)
    repeat(3) { ring.removeFirst() }
    ring.addAll(listOf(9, 10, 11))
    val backwards = ring.asReversed()
    backwards[1] = 20
    println(ring)
    edit(ring)
    println(ring)
    println(ring.toTypedArray().contentToString())
    val values = Values()
    println(values.copy().contentToString())
    val target = arrayOf<Int?>(7, 7, 7, 7, 7)
    println(values.copyInto(target) === target)
    println(target.contentToString())
    println(values.copyInto(arrayOfNulls<Int>(0)).contentToString())
}
