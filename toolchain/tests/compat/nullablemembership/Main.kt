private class Span : ClosedRange<Int>, Iterable<Int> {
    override val start: Int = 1
    override val endInclusive: Int = 5
    override fun contains(value: Int): Boolean = value == 4
    override fun iterator(): Iterator<Int> = (1..5).iterator()
}
private class SpanUntil : OpenEndRange<Int>, Iterable<Int> {
    override val start: Int = 2
    override val endExclusive: Int = 7
    override fun iterator(): Iterator<Int> = (2..6).iterator()
}

fun main() {
    val closed = Span()
    val open = SpanUntil()
    for (v in listOf<Int?>(null, 1, 2, 4, 6, 7)) {
        println(v in closed)
        println(v in open)
        println(closed.contains<Int, Span>(element = v))
        println(open.contains<Int, SpanUntil>(element = v))
    }
    val numbers = arrayOf<Int?>(2, 3)
    val required: Array<Int> = numbers.requireNoNulls()
    required[0] = 42
    println(required === numbers)
    println(numbers.contentToString())
}
