@file:OptIn(kotlin.time.ExperimentalTime::class)
import kotlin.time.*
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.milliseconds

private class LongClock(unit: DurationUnit) : AbstractLongTimeSource(unit) {
    var now = 0L
    override fun read(): Long = now
}

fun main() {
    val stamp = LongClock(DurationUnit.NANOSECONDS)
    val start = stamp.markNow()
    val distance = Long.MAX_VALUE / 4
    val a = start + distance.nanoseconds + distance.nanoseconds
    stamp.now = distance * 2
    val b = stamp.markNow()
    println(a - b)
    println(a.hashCode() == b.hashCode())
    val large = 4_611_686_018_428L.milliseconds
    println(large - 1.nanoseconds == large)
    println(-large + 1.nanoseconds == -large)
    for (unit in DurationUnit.entries) {
        val time = LongClock(unit)
        time.now = Long.MAX_VALUE - 1000
        val earlier = time.markNow()
        time.now += 513
        val later = time.markNow()
        val delta = 513.toDuration(unit)
        println(earlier + delta == later)
        println((later - earlier) == delta)
        println(earlier + Duration.INFINITE == later + Duration.INFINITE)
        println((later - 1.nanoseconds) - later)
    }
}
