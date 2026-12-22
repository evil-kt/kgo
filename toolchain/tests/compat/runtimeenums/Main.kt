import kotlin.enums.enumEntries
import kotlin.time.DurationUnit
import kotlin.reflect.KVariance
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.BufferOverflow

fun main() {
    val units = DurationUnit.entries
    println(units.joinToString { it.name + it.ordinal })
    println(units === enumEntries<DurationUnit>())
    val values = DurationUnit.values()
    values[0] = DurationUnit.DAYS
    println(units.first())
    println(DurationUnit.values().first())
    println(DurationUnit.valueOf("MICROSECONDS"))
    println(DurationUnit.HOURS.compareTo(DurationUnit.MILLISECONDS))
    println(KVariance.entries)
    println(enumValueOf<KVariance>("IN"))
    println(LazyThreadSafetyMode.entries)
    println(BufferOverflow.entries)
    println(CoroutineStart.entries)
    try { KVariance.valueOf("sideways") } catch (_: IllegalArgumentException) { println("invalid") }

    println(Double.NaN.toRawBits())
    val other = Double.fromBits(Double.NaN.toBits() or 9L)
    println(other.toBits())
    println(other.toRawBits())
    println(Float.NaN.toRawBits())
    println((null as IntArray?).contentToString())
}
