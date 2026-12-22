import kotlin.reflect.*
import kotlin.time.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.milliseconds

private fun indexed(value: IndexedValue<*>) {
    println(value.index)
    println(value.value)
}

fun main() {
    var n = 0
    fun record() = IndexedValue(++n, "x")
    val item = record().copy(value = "y")
    println(item)
    println(n)
    val original = item.copy()
    val shifted = item.copy(index = 10)
    println(listOf(item == original, shifted.index, item.value, item.hashCode() == original.hashCode()))
    indexed(shifted)
    val boxed: Any = item
    println(boxed is IndexedValue<*>)
    println((boxed as? IndexedValue<*>)?.value)
    println(IndexedValue::class.cast(boxed) == item)
    val (position, text) = shifted.copy(index = 11, value = "ok")
    println("$position:$text")

    val pair = 1 to "a"
    val (a,b) = pair.copy(second = "y")
    println("$a:$b")
    println(pair.copy(first = 3))
    println(pair.copy() === pair)
    val triple = Triple("a", 1, true)
    println(triple.copy(second = 3))
    println(triple.copy(first = "x", third = false))
    println(triple.copy() == triple)
    val replacement = pair::copy
    println(replacement(2, "b"))
    val replaceThird = Triple<String, Int, Boolean>::copy
    println(replaceThird(triple, "c", 7, false))

    val measurement = TimedValue("elapsed", 1.seconds)
    val copied = measurement.copy(duration = 2.milliseconds)
    val (tag, duration) = copied.copy(value = "time")
    println(tag)
    println(duration)
    println(measurement.copy() == measurement)
    println(measurement.copy() === measurement)
    val projection = KTypeProjection.covariant(typeOf<String?>())
    val projection2 = projection.copy(variance = KVariance.IN)
    println(projection2.variance)
    println(projection2.type?.isMarkedNullable)
    println(projection.copy() == projection)
    println(KTypeProjection.STAR.copy() == KTypeProjection.STAR)
    try {
        projection.copy(variance = null)
    } catch (x: IllegalArgumentException) {
        println("checked")
    }
}
