import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

private class Child : IllegalArgumentException("child")

private fun describe(t: Throwable, expected: kotlin.reflect.KClass<*>) {
    println(t::class.simpleName)
    println(t::class.qualifiedName == expected.qualifiedName)
    println(t::class.isInstance(Child()))
}

fun main() {
    describe(IllegalArgumentException("outer"), IllegalArgumentException::class)
    describe(Child(), Child::class)
    val base: Throwable = IllegalArgumentException()
    println(base::class == IllegalArgumentException::class)
    println(base::class.isInstance(NumberFormatException("number")))
    val values = listOf<Any>(Regex("a\\\\b"), StringBuilder("text"), 1.seconds,
        Instant.fromEpochMilliseconds(8), Uuid.parse("12345678-1234-4678-9234-567812345678"))
    // Some JVM classes are typealiases with java.lang qualified names.
    val expected = listOf<kotlin.reflect.KClass<*>>(Regex::class, StringBuilder::class, kotlin.time.Duration::class,
        Instant::class, Uuid::class)
    for ((i, v) in values.withIndex()) {
        println(v::class.simpleName)
        println(v::class.qualifiedName == expected[i].qualifiedName)
        println(v::class == expected[i])
    }
    println(Regex("x[ae]?", RegexOption.IGNORE_CASE).toString())
}
