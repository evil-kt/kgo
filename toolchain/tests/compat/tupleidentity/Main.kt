import kotlin.reflect.*
import kotlin.time.*

private fun wide(input: Pair<Int, String>): Pair<Number, Any> = input
private fun wider(input: Triple<String, Int, Long>): Triple<Any, Number, Number> = input
private fun time(input: TimedValue<Int>): TimedValue<*> = input

fun main() {
    val value = 1 to "abc"
    val expanded = wide(value)
    val erased: Any = value
    val direct = Pair::class.cast(erased)
    println(listOf(expanded === value, value === direct, expanded === direct, direct == expanded))
    println(expanded === wide(value))
    println(expanded !== wide(1 to "abc"))
    println((expanded as Any) === (erased as Pair<*, *>))
    val items = Triple("a", 2, 3L)
    val triple = wider(items)
    println(listOf(triple === items, triple === Triple::class.cast(items), triple == items))
    println(triple !== wider(Triple("a", 2, 3L)))
    val stamp = TimedValue(7, Duration.ZERO)
    val timed = time(stamp)
    println(listOf(timed === stamp, timed === TimedValue::class.cast(stamp), stamp == timed))
    val a = TimeSource.Monotonic.markNow()
    val b = TestTimeSource().markNow()
    println(a::class == TimeSource.Monotonic.ValueTimeMark::class)
    println(TimeSource.Monotonic.ValueTimeMark::class.isInstance(a))
    println(TimeSource.Monotonic.ValueTimeMark::class.isInstance(b))
}
