@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin.time

import gokotlin.internal.GoRuntime
import kotlin.contracts.*
import gokotlin.internal.GoIntrinsic

internal const val NANOS_PER_SECOND: Int = 1_000_000_000
internal inline fun isLeapYear(year: Int): Boolean =
    year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
public annotation class ExperimentalTime

@GoRuntime("Instant")
public class Instant private constructor(): Comparable<Instant> {
    @get:GoIntrinsic("\$0.Seconds")
    public val epochSeconds:Long
    @get:GoIntrinsic("\$0.Nano")
    public val nanosecondsOfSecond:Int
    @GoIntrinsic("\$0.Millis()")
    public fun toEpochMilliseconds():Long
    @GoIntrinsic("\$0.Add(\$1)")
    public operator fun plus(duration:Duration):Instant
    @GoIntrinsic("\$0.Sub(\$1)")
    public operator fun minus(duration:Duration):Instant
    @GoIntrinsic("\$0.Since(\$1)")
    public operator fun minus(other:Instant):Duration
    @GoIntrinsic("\$0.CompareTo(\$1)")
    public override operator fun compareTo(other:Instant):Int
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
    @GoIntrinsic("\$0.HashCode()")
    public override fun hashCode():Int
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other:Any?):Boolean
    public companion object {
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.MinimumInstant)")
        internal val MIN: Instant
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.MaximumInstant)")
        internal val MAX: Instant
        @Deprecated("Use Clock.System.now()", level=DeprecationLevel.ERROR)
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.SystemClock.Now()")
        public fun now():Instant
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.EpochMillis(\$0)")
        public fun fromEpochMilliseconds(epochMilliseconds:Long):Instant
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.EpochSeconds(\$0, \$1)")
        public fun fromEpochSeconds(epochSeconds:Long,nanosecondAdjustment:Long=0L):Instant
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.EpochSeconds(\$0, int64(\$1))")
        public fun fromEpochSeconds(epochSeconds:Long,nanosecondAdjustment:Int):Instant
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseInstant(\$0,true)")
        public fun parse(input:CharSequence):Instant
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseInstant(\$0,false)")
        public fun parseOrNull(input:CharSequence):Instant?
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.DistantPast)")
        public val DISTANT_PAST:Instant
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.DistantFuture)")
        public val DISTANT_FUTURE:Instant
    }
}
public inline val Instant.isDistantPast:Boolean get() = this <= Instant.DISTANT_PAST
public inline val Instant.isDistantFuture:Boolean get() = this >= Instant.DISTANT_FUTURE

@GoRuntime("KotlinClock",pointer=false)
public interface Clock {
    @GoIntrinsic("\$0.Now()")
    public fun now():Instant
    @GoRuntime("Clock",singleton="SystemClock")
    public object System:Clock {
        @GoIntrinsic("\$0.Now()")
        public override fun now():Instant
    }
    public companion object
}

@GoRuntime("TimeSource")
public interface TimeSource {
    @GoIntrinsic("\$0.Mark()")
    public fun markNow(): TimeMark
    @GoRuntime("TimeSource")
    public interface WithComparableMarks:TimeSource {
        @GoIntrinsic("\$0.Mark()")
        public override fun markNow():ComparableTimeMark
    }
    @GoRuntime("TimeSource",singleton="MonotonicTime")
    public object Monotonic : WithComparableMarks {
        @GoIntrinsic("\$0.Mark()")
        public override fun markNow():ValueTimeMark
        @GoIntrinsic("\$0.String()")
        public override fun toString():String

        @GoRuntime("TimeMark")
        public class ValueTimeMark private constructor():ComparableTimeMark{
            @GoIntrinsic("\$0.Elapsed()")
            public override fun elapsedNow():Duration
            @GoIntrinsic("\$0.Add(\$1)")
            public override operator fun plus(duration:Duration):ValueTimeMark
            @GoIntrinsic("\$0.Sub(\$1)")
            public override operator fun minus(duration:Duration):ValueTimeMark
            @GoIntrinsic("!\$0.Elapsed().Negative()")
            public override fun hasPassedNow():Boolean
            @GoIntrinsic("\$0.Elapsed().Negative()")
            public override fun hasNotPassedNow():Boolean
            @GoIntrinsic("\$0.Since(\$1)")
            public override operator fun minus(other:ComparableTimeMark):Duration
            @GoIntrinsic("\$0.Since(\$1)")
            public operator fun minus(other:ValueTimeMark):Duration
            @GoIntrinsic("\$0.CompareTo(\$1)")
            public override operator fun compareTo(other:ComparableTimeMark):Int
            @GoIntrinsic("\$0.CompareTo(\$1)")
            public operator fun compareTo(other:ValueTimeMark):Int
        }
    }
    public companion object
}

@GoRuntime("TimeSource")
public abstract class AbstractLongTimeSource(
    @get:GoIntrinsic("\$0.Unit") protected val unit:DurationUnit
):TimeSource.WithComparableMarks{
    protected abstract fun read():Long
    @GoIntrinsic("\$0.Mark()")
    public open override fun markNow():ComparableTimeMark
}

@GoRuntime("TimeSource")
public abstract class AbstractDoubleTimeSource(
    @get:GoIntrinsic("\$0.Unit") protected val unit:DurationUnit
):TimeSource.WithComparableMarks{
    protected abstract fun read():Double
    @GoIntrinsic("\$0.Mark()")
    public open override fun markNow():ComparableTimeMark
}

@GoRuntime("TimeSource")
public class TestTimeSource : AbstractLongTimeSource {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.TestClockSource()")
    public constructor():super(DurationUnit.NANOSECONDS)
    @GoIntrinsic("\$0.Read()")
    protected override fun read():Long
    @GoIntrinsic("\$0.Advance(\$1)", statement=true)
    public operator fun plusAssign(duration:Duration)
}
@GoRuntime("TimeMark")
public interface TimeMark {
    @GoIntrinsic("\$0.Elapsed()")
    public fun elapsedNow():Duration
    @GoIntrinsic("\$0.Add(\$1)")
    public operator fun plus(duration: Duration):TimeMark
    @GoIntrinsic("\$0.Sub(\$1)")
    public operator fun minus(duration:Duration):TimeMark
    @GoIntrinsic("!\$0.Elapsed().Negative()")
    public fun hasPassedNow():Boolean
    @GoIntrinsic("\$0.Elapsed().Negative()")
    public fun hasNotPassedNow():Boolean
}
@GoRuntime("TimeMark")
public interface ComparableTimeMark : TimeMark, Comparable<ComparableTimeMark> {
    @GoIntrinsic("\$0.Add(\$1)")
    public override operator fun plus(duration: Duration):ComparableTimeMark
    @GoIntrinsic("\$0.Sub(\$1)")
    public override operator fun minus(duration: Duration):ComparableTimeMark
    @GoIntrinsic("\$0.Since(\$1)")
    public operator fun minus(other: ComparableTimeMark):Duration
    @GoIntrinsic("\$0.CompareTo(\$1)")
    public override operator fun compareTo(other:ComparableTimeMark):Int
    @GoIntrinsic("\$0.Equals(\$1)")
    override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.HashCode()")
    override fun hashCode():Int
}

@GoRuntime("TimedValue")
public class TimedValue<T> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.MeasureValue(\$0,\$1)")
    public constructor(value:T,duration:Duration)
    @get:GoIntrinsic("\$0.Value")
    public val value:T
    @get:GoIntrinsic("\$0.Elapsed")
    public val duration:Duration
    @GoIntrinsic("\$0.Value")
    public operator fun component1():T
    @GoIntrinsic("\$0.Elapsed")
    public operator fun component2():Duration

    public inline fun copy(value: T = this.value, duration: Duration = this.duration): TimedValue<T> =
        TimedValue(value, duration)
}
@GoIntrinsic("\$0.AsClock(\$1)")
public fun TimeSource.asClock(origin:Instant):Clock
public inline fun TimeSource.measureTime(block:()->Unit):Duration {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val start=markNow()
    block()
    return start.elapsedNow()
}
public inline fun measureTime(block:()->Unit):Duration {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return TimeSource.Monotonic.measureTime(block)
}
public inline fun <T> TimeSource.measureTimedValue(block:()->T):TimedValue<T> {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val start=markNow()
    val result=block()
    return TimedValue(result,start.elapsedNow())
}
public inline fun <T> measureTimedValue(block:()->T):TimedValue<T> {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return TimeSource.Monotonic.measureTimedValue(block)
}
