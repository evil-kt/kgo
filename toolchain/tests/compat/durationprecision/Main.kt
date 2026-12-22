import kotlin.time.*
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

fun main() {
    for (text in listOf("PT4611686018427387.902S", "PT4611686018427387.903S",
                        "-PT4611686018427387.902S", "P53375995583DT15H36M27.9029999995S",
                        "9223372036854775807.99999999999us", "0.0000000005h",
                        "0.00000000049s", "-0.50000000000000ns", "1234567890123456789012ns")) {
        val value = Duration.parseOrNull(text)
        println(value)
        println(value?.toIsoString())
    }
    val d = 1.25.seconds
    println(d.toString(DurationUnit.MILLISECONDS, 2))
    println(516.nanoseconds.toString(DurationUnit.MICROSECONDS, 4))
    try { d.toString(DurationUnit.DAYS, -1) } catch (_: IllegalArgumentException) { println("bad digits") }
    try { Duration.parse("1s 4h") } catch (e: IllegalArgumentException) { println(e.message) }
    try { Duration.parseIsoString("nope") } catch (e: IllegalArgumentException) { println(e.message) }
}
