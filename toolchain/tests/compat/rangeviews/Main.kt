@file:OptIn(kotlin.text.unicode.ExperimentalUnicodeApi::class)
import kotlin.reflect.*
import kotlin.text.unicode.*

private class Segment(private val low: Int, private val high: Int) : ClosedRange<Int> {
    var accesses = 0
    override val start: Int get() { accesses++; return low }
    override val endInclusive: Int get() { accesses++; return high }
}

private class Half : OpenEndRange<Int> {
    override val start = 10
    override val endExclusive = 20
}

private class Interval : ClosedFloatingPointRange<Double> {
    override val start = 1.0
    override val endInclusive = 2.0
    override fun lessThanOrEquals(a: Double, b: Double): Boolean = a <= b
}

private fun inspect(value: Any) {
    println(listOf(value is ClosedRange<*>, value is OpenEndRange<*>, value is ClosedFloatingPointRange<*>))
    val closed = value as? ClosedRange<*>
    val open = OpenEndRange::class.safeCast(value)
    val real = ClosedFloatingPointRange::class.safeCast(value)
    println(listOf(closed?.start, closed?.endInclusive, closed?.isEmpty(), open?.start, open?.endExclusive, real?.start))
    println(listOf(closed === value, open === value, real === value))
}

fun main() {
    val example = Segment(1, 2)
    val reference: Any = example
    val closed = ClosedRange::class.cast(reference)
    println(example.accesses)
    println(closed.start)
    println(example.accesses)
    inspect(example)
    inspect(Half())
    inspect(Interval())
    inspect(1..4)
    inspect(2..6 step 2)
    inspect("ab".."ef")
    inspect("az"..<"xx")
    inspect(1.0..2.0)
    inspect(1.0..<2.0)
    inspect(2.0f..1.0f)
    inspect(2L..1L)
    inspect('A'..'Z')
    val full: Any = 1..Int.MAX_VALUE
    println(OpenEndRange::class.isInstance(full))
    val boxed: Any = arrayListOf(1, 2)
    val deque: Any = ArrayDeque(listOf(1, 2))
    println(AbstractMutableList::class.isInstance(boxed))
    println(AbstractMutableList::class.isInstance(deque))
    println(AbstractMutableList::class.cast(deque).first())
    println(StringBuilder("a") < StringBuilder("b"))
    println(StringBuilder("😀") < StringBuilder("\ue000"))
    println(StringBuilder("a").compareTo(StringBuilder("a")))
}
