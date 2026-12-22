@file:OptIn(ExperimentalUnsignedTypes::class)
@file:Suppress("DEPRECATION")

private fun join(vararg rest: String) = arrayOf("one") + rest

fun main() {
    val items = listOf("a", "bb", "cd")
    println(items.sumOf { 1 })
    println(items.sumOf { if (it.length == 1) 3 else 5 })
    println(items.sumOf { 1L })
    println(items.sumOf { 1U })
    println(items.sumOf { 1UL })
    println(sequenceOf('a', 'b').sumOf { 1 })
    println("text".sumOf { 1U })
    println(emptyList<Nothing>().sumOf { 1 })
    println(uintArrayOf(2u, 4u).sumBy { it / 2u })
    println(ubyteArrayOf(3u, 4u).sumBy { it.toUInt() })
    println(arrayOf(1, 2).sumOf { 2 })
    println(join("two", "three").joinToString())

    val src: Array<out Int> = arrayOf(1, 2, 3)
    val any = arrayOfNulls<Any?>(4)
    val intoAny: Array<Any?> = src.copyInto(any, 1)
    println(intoAny === any)
    println(intoAny.contentToString())
    val numbers = Array<Number>(3) { 0.0 }
    val intoNumbers: Array<Number> = src.copyInto(numbers)
    val projected: Array<in Number> = intoNumbers
    val intoProjection: Array<in Number> = src.copyInto(projected, 0, 2)
    println(intoProjection === projected)
    println(numbers.contentToString())

    val projectedMap: Map<out String, Int> = mapOf("a" to 1, "b" to 2)
    val keys: Map<String, Int> = projectedMap.filterKeys { it == "a" }
    val values: Map<String, Int> = projectedMap.filterValues { it % 2 == 0 }
    println(keys)
    println(values)
    println((projectedMap + ("c" to 4)).values.sum())
    println(hashSetOf(1, 2, 3).sumOf { 1 })
    println(HashMap<String, String>(0, 1.5f).size)
    println(LinkedHashSet<Int>(10, 0.5f).size)
    try { HashSet<Int>(10, Float.NaN) } catch (_: IllegalArgumentException) { println("nan") }
    try { LinkedHashMap<Int, Int>(10, 0f) } catch (_: IllegalArgumentException) { println("zero") }
}
