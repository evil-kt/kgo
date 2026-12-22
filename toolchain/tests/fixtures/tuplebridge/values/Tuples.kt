package values

class Record(val label: String)

private val shared = 41 to "ok"
private val triple = Triple("v", 42, true)

fun cached(): Pair<Int, String> = shared
fun cachedTriple(): Triple<String, Int, Boolean> = triple

fun <T> choose(value: T, present: Boolean): Pair<T, Int>? =
    if (present) value to 7 else null

fun findRecord(present: Boolean): Pair<Record, Int>? =
    if (present) Record("value") to 9 else null

fun dimensions(values: Array<String>): Pair<Int, String> =
    values.size to values.joinToString()

@Throws(IllegalArgumentException::class)
fun checked(value: Int): Pair<Int, String> {
    require(value >= 0) { "negative" }
    return shared
}

@Throws(IllegalArgumentException::class)
fun conditional(value: Int): Triple<String, Int, Boolean>? {
    require(value >= 0) { "negative" }
    return if (value == 0) null else triple
}
