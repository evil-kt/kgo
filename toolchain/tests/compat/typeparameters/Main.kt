import kotlin.reflect.*

class ParamBox<out Element : CharSequence> {
    fun element(): KType = typeOf<List<Element>>().arguments.single().type!!
}

fun <T> itemType(): KType = typeOf<ArrayList<T>>().arguments.single().type!!
fun <T : Comparable<T>> comparableType(): KType = typeOf<List<T>>().arguments.single().type!!

private fun dump(type: KType) {
    val p = type.classifier as KTypeParameter
    println(p.name)
    println(p.variance)
    println(p.isReified)
    println(type.isMarkedNullable)
    println(p.upperBounds.size)
    println(p.upperBounds.first().classifier == Any::class)
    println(p.upperBounds.first().classifier == CharSequence::class)
    println(p.upperBounds.first().classifier == Comparable::class)
}

fun main() {
    dump(itemType<Int>())
    dump(ParamBox<String>().element())
    dump(comparableType<Int>())
    println(itemType<Int>().classifier == itemType<String>().classifier)
    println(itemType<Int>().classifier != comparableType<Int>().classifier)
}
