@file:Suppress("UNCHECKED_CAST")
import kotlin.reflect.*

private fun inspect(value: Any) {
    println(value::class == Array<Any>::class)
    println(value::class == Array<Number>::class)
    println(value::class == Array<CharSequence>::class)
    println(Array<CharSequence>::class.isInstance(value))
    println(Array<Number>::class.isInstance(value))
    println((value as? Array<CharSequence>)?.size)
    println((value as? Array<Number>)?.size)
}
private fun varargs(vararg input: Number) = inspect(input)

fun main() {
    inspect(emptyArray<Number>())
    inspect(emptyArray<CharSequence>())
    inspect(arrayOfNulls<Number>(2))
    inspect(arrayOf<Any>("a", "b"))
    inspect(arrayOf("a", "b"))
    inspect(arrayOf<CharSequence>(StringBuilder("a"), "b"))
    inspect(arrayOf<Int?>(null, 3))
    inspect(listOf<Number>(1, 1.5).toTypedArray())
    varargs(1, 2L)
    val nullable = arrayOfNulls<Number>(2)
    val wide = Array<Any>::class.cast(nullable)
    wide[0] = 5
    try { wide[1] = "wrong" } catch (e: RuntimeException) { println("rejected") }
    println(nullable.contentToString())
    val nested: Any = arrayOf(arrayOf<Number>(1, 1.5))
    println(nested::class == Array<Array<Number>>::class)
    println(nested::class == Array<Array<Any>>::class)
    println((nested as? Array<Array<Number>>)?.first()?.contentToString())
    println((arrayOf(arrayOf<Any>(1)) as Any as? Array<Array<Number>>) == null)
    val concrete = arrayOf(2, 3)
    val asNumber: Array<out Number> = concrete
    println(asNumber::class == Array<Int>::class)
    println(asNumber.copyOf()::class == Array<Int>::class)
    println((asNumber as Any as? Array<Any>) === concrete)
    println((asNumber as Any as? Array<CharSequence>) == null)
    println(Array<Number>::class.cast(concrete) === concrete)
    println(Array<Number>::class.safeCast(concrete)?.first())
}
