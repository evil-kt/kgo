package operations

import kotlinx.coroutines.yield
import kotlin.go.asArray

fun decorate(values: Array<String>): Array<String> {
    if (values.isNotEmpty()) values[0] = "[" + values[0] + "]"
    return values
}

fun sizeOrMissing(values: Array<String>?): Int = values?.size ?: -1

fun <T> passthrough(values: Array<T>): Array<T> = values

@Throws(IllegalArgumentException::class)
fun checked(values: Array<String>): Array<String> {
    require(values.isNotEmpty()) { "empty input" }
    return decorate(values)
}

suspend fun shifted(values: Array<String>): Array<String> {
    yield()
    return checked(values)
}

fun roundTrip(values: Array<String>): Array<String> {
    val result = changeFirst(values).asArray()
    result[1] = "Kotlin"
    return result
}
