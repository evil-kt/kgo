import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.KTypeProjection
import kotlin.reflect.typeOf

@RequiresOptIn
private annotation class ProbeMarker

@ProbeMarker
private fun restrictedValue() = 1

@OptIn(ProbeMarker::class)
private fun verifyOptIn() { check(restrictedValue() == 1) }

// Each test uses this same set of positive and negative inputs. These are
// example values, not an attempt to create an instance of every classifier.
private val values = arrayOf<Any?>(
    null, true, 'A', 7.toByte(), 7.toShort(), 7, 7L, 7u, 7uL, 7u.toUByte(), 7u.toUShort(), 7.0f, 7.0,
    "", Any(), Unit, Int::class, typeOf<String>(), KTypeProjection.STAR, (1 to 2),
    Triple("a", 3, 4L), IndexedValue(2, "hi"), Result.success("yes"),
    (0..2), (0..2 step 2), (4L..6L), ('a'..'e'), (1u..2u), 1..5 step 1, (0.5..1.5),
    arrayOf(1, 2), intArrayOf(1), byteArrayOf(1), ubyteArrayOf(1u),
    arrayListOf(1), hashMapOf(1 to 1), linkedMapOf("a" to "b"), hashSetOf(1), linkedSetOf("a"), ArrayDeque<Int>(),
    IllegalStateException("broken"), IllegalArgumentException(), RuntimeException(),
    NumberFormatException(), NullPointerException(), AssertionError(), Error(),
    StringBuilder(), Regex("a"), RegexOption.IGNORE_CASE, Regex("a").matchEntire("a")!!.groups[0],
    kotlin.time.Duration.ZERO, kotlin.time.Instant.fromEpochMilliseconds(0), kotlin.time.TestTimeSource(),
    kotlin.time.TimeSource.Monotonic, kotlin.time.Clock.System, kotlin.uuid.Uuid.NIL,
    kotlin.io.encoding.Base64.Default, kotlin.io.encoding.Base64.UrlSafe,
    kotlin.coroutines.EmptyCoroutineContext, KotlinVersion.CURRENT
)

private fun examine(id: Int, token: KClass<*>, type: KType?, nullable: KType?, arity: Int) {
    val name = checkNotNull(token.qualifiedName)
    check(checkNotNull(token.simpleName) == name.substringAfterLast('.'))
    check(!token.isInstance(null))
    if (type != null) {
        check(nullable != null && type.classifier == token && nullable.classifier == token)
        check(type.arguments.size == arity && type.arguments.all { it == KTypeProjection.STAR })
        check(type.arguments == nullable.arguments)
        check(!type.isMarkedNullable && nullable.isMarkedNullable && type != nullable)
    } else {
        check(nullable == null && token == Nothing::class)
    }
    val hits = values.indices.filter { token.isInstance(values[it]) }
    println("$id\tvalue\t$name/$arity/${values.size}/$hits")
}
