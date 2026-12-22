@file:OptIn(kotlin.ExperimentalUnsignedTypes::class, kotlin.time.ExperimentalTime::class, kotlin.concurrent.atomics.ExperimentalAtomicApi::class, kotlin.io.encoding.ExperimentalEncodingApi::class, kotlin.uuid.ExperimentalUuidApi::class)

import kotlin.concurrent.atomics.*
import kotlin.reflect.*
import kotlin.time.*
import kotlin.uuid.*
import kotlin.io.encoding.*
import kotlin.coroutines.*
import kotlinx.coroutines.*

private fun inspect(token: KClass<*>, value: Any) {
    val actual = value::class
    // JVM atomics use java.util.concurrent names. Check consistency
    // between the static and dynamic classifiers on each target.
    println(listOf(token.simpleName == actual.simpleName, token.qualifiedName == actual.qualifiedName, actual == token,
        token.isInstance(value), actual.isInstance(value), actual.isInstance(42),
        actual.isInstance("value"), token.hashCode() == actual.hashCode()))
}

private data class Tag<T>(val value: T)

fun main() {
    inspect(Pair::class, 1 to 2)
    inspect(Triple::class, Triple("a", 3, 1L))
    inspect(IndexedValue::class, IndexedValue(2, 'a'))
    inspect(Tag::class, Tag("a"))
    inspect(Result::class, Result.success("yes"))
    inspect(Result::class, Result.failure<Int>(IllegalArgumentException()))
    inspect(KotlinVersion::class, KotlinVersion.CURRENT)
    inspect(Unit::class, Unit)
    inspect(IntRange::class, 1..2)
    inspect(LongRange::class, 1L..2L)
    inspect(CharRange::class, 'a'..'b')
    inspect(UIntRange::class, 1u..2u)
    inspect(ULongRange::class, 1uL..2uL)
    inspect(IntProgression::class, 1..9 step 2)
    inspect(LongProgression::class, 1L..9L step 2)
    inspect(CharProgression::class, 'a'..'z' step 2)
    inspect(UIntProgression::class, 1u..9u step 2)
    inspect(ULongProgression::class, 1uL..9uL step 2)
    inspect(TimedValue::class, TimedValue("a", Duration.ZERO))
    inspect(Duration::class, Duration.ZERO)
    inspect(Instant::class, Instant.fromEpochMilliseconds(0))
    inspect(TestTimeSource::class, TestTimeSource())
    inspect(Uuid::class, Uuid.NIL)
    inspect(Regex::class, Regex("[a-z]"))
    inspect(MatchGroup::class, Regex("a").find("a")!!.groups[0]!!)
    inspect(StringBuilder::class, StringBuilder("a"))
    inspect(HexFormat::class, HexFormat.Default)
    inspect(KTypeProjection::class, KTypeProjection.STAR)
    inspect(CoroutineName::class, CoroutineName("x"))
    inspect(EmptyCoroutineContext::class, EmptyCoroutineContext)
    inspect(ArrayList::class, arrayListOf(5))
    inspect(HashMap::class, hashMapOf(1 to "x"))
    inspect(LinkedHashMap::class, linkedMapOf(1 to "x"))
    inspect(HashSet::class, hashSetOf(3))
    inspect(LinkedHashSet::class, linkedSetOf(3))
    inspect(ArrayDeque::class, ArrayDeque(listOf(1,2)))
    inspect(LazyThreadSafetyMode::class, LazyThreadSafetyMode.NONE)
    inspect(RegexOption::class, RegexOption.COMMENTS)
    inspect(KVariance::class, KVariance.OUT)
    inspect(DurationUnit::class, DurationUnit.SECONDS)
    inspect(AtomicInt::class, AtomicInt(3))
    inspect(AtomicLong::class, AtomicLong(3L))
    inspect(AtomicBoolean::class, AtomicBoolean(false))
    inspect(AtomicReference::class, AtomicReference("word"))
    inspect(AtomicIntArray::class, AtomicIntArray(3))
    inspect(AtomicLongArray::class, AtomicLongArray(2))
    inspect(AtomicArray::class, AtomicArray(arrayOf("abc")))
}
