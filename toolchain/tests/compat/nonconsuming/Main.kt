private class Counter(private val values: List<Int>) : Iterable<Int> {
    var reads = 0
    var checks = 0
    var opens = 0
    override fun iterator(): Iterator<Int> {
        opens++
        return object : Iterator<Int> {
            var position = 0
            override fun hasNext(): Boolean {
                checks++
                return position < values.size
            }
            override fun next(): Int {
                reads++
                return values[position++]
            }
        }
    }
    override fun toString(): String = "$opens/$checks/$reads"
}

private class Sized(override val size: Int) : AbstractCollection<Int>() {
    override fun iterator(): Iterator<Int> = error("iteration not needed")
}

private fun query(input: Iterable<Int>) {
    println(input.any())
    println(input.none())
    println(input.count())
}

fun main() {
    val source = Counter(listOf(5, 6))
    println(source.any())
    println(source)
    println(source.none())
    println(source)
    println(source.any { it > 0 })
    println(source)
    val empty = Counter(emptyList())
    query(empty)
    println(empty)
    val cursor = source.iterator()
    val once = cursor.asSequence()
    println(once.any())
    println(cursor.next())
    val sample = Counter(listOf(4))
    val s = Sequence { sample.iterator() }
    println(s.any())
    println(s.none())
    println(sample)
    query(Sized(2))
    val nothing: Iterable<Int> = Sized(0)
    query(nothing)
    println(nothing.none { true })
    println(nothing.any { true })
    println(nothing.count { true })
    println(nothing.all { false })
}
