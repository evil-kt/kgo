@file:OptIn(kotlin.time.ExperimentalTime::class, ExperimentalStdlibApi::class)
import kotlin.time.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds

fun main() {
    val t = Instant.parse("2025-01-01T02:30:00.123456789+02:30")
    println(t)
    println(t.epochSeconds)
    println(t.nanosecondsOfSecond)
    println(t.toEpochMilliseconds())
    println(t.hashCode())
    println(t - 1000.nanoseconds)
    println(Instant.fromEpochSeconds(0,-1))
    println(Instant.fromEpochMilliseconds(-1))
    println(Instant.DISTANT_FUTURE)
    println(Instant.DISTANT_PAST)
    println(Instant.parseOrNull("2023-02-29T03:02:01Z"))
    println(Clock.System.now() > Instant.fromEpochMilliseconds(0))
    val time=TestTimeSource()
    val mark=time.markNow()
    val next=mark+3.seconds
    println(next.hasPassedNow())
    time+=500.milliseconds
    println(mark.elapsedNow())
    val c=time.asClock(t)
    val (value,length)=time.measureTimedValue {
        time+=3.seconds
        42
    }
    println(value)
    println(length)
    println(next.hasPassedNow())
    println(next-mark)
    println(c.now()-t)
    println(measureTime { 1+1 }.isNegative())
}
