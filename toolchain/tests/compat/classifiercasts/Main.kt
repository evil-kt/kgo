@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class, kotlin.time.ExperimentalTime::class, kotlin.io.encoding.ExperimentalEncodingApi::class, kotlin.text.unicode.ExperimentalUnicodeApi::class)
@file:Suppress("UNCHECKED_CAST")

import kotlin.concurrent.atomics.*
import kotlin.reflect.*
import kotlin.time.*
import kotlin.io.encoding.*
import kotlin.text.unicode.*
import kotlin.coroutines.*
import kotlinx.coroutines.CoroutineName

private fun numbers(value: Any?) {
    println(listOf(value is IntRange, value is IntProgression, value is IntRange?,
        IntRange::class.isInstance(value), IntProgression::class.isInstance(value),
        value as? IntRange, IntRange::class.safeCast(value)))
}

private fun ref(value: Any) {
    println(listOf(value is AtomicInt, value is AtomicReference<*>, value is AtomicIntArray, value is AtomicArray<*>,
        AtomicInt::class.isInstance(value), AtomicReference::class.isInstance(value),
        AtomicIntArray::class.isInstance(value), AtomicArray::class.isInstance(value)))
}

fun main() {
    numbers(null)
    numbers(2..6)
    numbers(2..6 step 2)
    numbers(2L..6L)
    val stepped: IntProgression = 1..7 step 1
    println(stepped as? IntRange)
    try {
        println(stepped as IntRange)
    } catch (expected: ClassCastException) {
        println("not a range")
    }
    val ref = AtomicReference(4)
    val array = AtomicArray(arrayOf(7, 8))
    ref(AtomicInt(4))
    ref(ref)
    ref(AtomicIntArray(2))
    ref(array)
    val value: Any = ref
    val values: Any = array
    val projected = value as AtomicReference<*>
    val map = values as AtomicArray<*>
    val token = AtomicReference::class.cast(value)
    val table = AtomicArray::class.cast(values)
    println(listOf(projected === ref, token === ref, table === array, map === array))
    println(listOf(projected.load(), token.load(), map.loadAt(1), table.loadAt(1)))
    ref.store(9)
    array.storeAt(1, 11)
    println(listOf(projected.load(), token.load(), map.loadAt(1), table.loadAt(1)))
    val raw: Any = Result.success("ok")
    val failed: Any = Result.failure<Int>(IllegalStateException("test"))
    println((raw as Result<*>).getOrNull())
    println(Result::class.cast(failed).exceptionOrNull()?.message)
    println(Result::class.safeCast(1))
    val one: Any = TimedValue("done", Duration.ZERO)
    println((one as? TimedValue<*>)?.value)
    println(TimedValue::class.cast(one) == one)
    val two: Any = Pair("two", 27)
    val three: Any = Triple('x', true, 5L)
    println(Pair::class.cast(two).first)
    println((two as Pair<*, *>).second)
    println(Triple::class.cast(three).third)
    println((three as Triple<*, *, *>).second)
    val source: Any = TimeSource.Monotonic
    println(listOf(source is TestTimeSource, TestTimeSource::class.isInstance(source)))
    println(EmptyCoroutineContext::class.isInstance(CoroutineName("outer")))
    println(Clock.System::class.isInstance(Clock.System))
    println(Base64.Default::class.isInstance(Base64.UrlSafe))
    println(Base64.Default::class.isInstance(Base64.Default))
}
