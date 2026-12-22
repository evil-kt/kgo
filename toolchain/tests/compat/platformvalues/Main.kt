import kotlin.random.Random
import kotlin.time.TimeSource

fun main() {
    // Both targets choose their default generator and clock. Compare
    // typed round-trips within each run, never the random streams.
    val description = TimeSource.Monotonic.toString()
    check(description.isNotBlank())
    val ints = IntArray(64) { Random.nextInt() }
    val longs = LongArray(64) { Random.nextLong() }
    val flags = BooleanArray(64) { Random.nextBoolean() }
    for (i in ints.indices) {
        check(ints[i].toString().toInt() == ints[i])
        check(longs[i].toString().toLong() == longs[i])
        check(flags[i].toString().toBooleanStrict() == flags[i])
    }
    println(ints.size + longs.size + flags.size)
}
