@file:Suppress("UNCHECKED_CAST")

private fun same(a: Any?, b: Any?) = a === b

private fun inspectList(value: Any) {
    println(value is MutableList<*>)
    println(value is ArrayList<*>)
    val list = value as? MutableList<String>
    if (list != null) {
        println(runCatching { list[0] = "x" }.isSuccess)
        println(runCatching { list.add("y") }.isSuccess)
    }
    println(value)
}
private fun inspectSet(value: Any) {
    println(value is MutableSet<*>)
    println(value is LinkedHashSet<*>)
    val set = value as? MutableSet<String>
    if (set != null) println(runCatching { set.add("y") }.isSuccess)
    println(value)
}
private fun inspectMap(value: Any) {
    println(value is MutableMap<*, *>)
    println(value is LinkedHashMap<*, *>)
    val map = value as? MutableMap<String,Int>
    if (map != null) println(runCatching { map["x"] = 9 }.isSuccess)
    println(value)
}

fun main() {
    println(listOf(element = "one"))
    println(listOfNotNull(element = 12))
    println(listOfNotNull<Int>(element = null))
    println(setOf(element = "two"))
    println(setOfNotNull(element = 17))
    println(setOfNotNull<Int>(element = null))
    println(mapOf(pair = 3 to "three"))
    println(sequenceOf(element = "four").toList())
    println(same(emptyList<Int>(), listOf<String>()))
    println(same(emptySet<Int>(), setOf<String>()))
    println(same(emptyMap<Int,Int>(), mapOf<String,String>()))
    println(same(emptySequence<Int>(), sequenceOf<String>()))
    println(same(listOf(12), listOf(12)))
    println(same(mutableListOf<String>(), mutableListOf<String>()))
    println(same(mutableSetOf<String>(), mutableSetOf<String>()))
    println(same(mutableMapOf<String,Int>(), mutableMapOf<String,Int>()))
    inspectList(emptyList<String>())
    inspectList(listOf("a"))
    inspectList(listOf("a","b"))
    inspectList(listOf(*arrayOf("a")))
    inspectList(mutableListOf("a"))
    inspectSet(emptySet<String>())
    inspectSet(setOf("a"))
    inspectSet(setOf("a","b"))
    inspectSet(mutableSetOf("a"))
    inspectMap(emptyMap<String,Int>())
    inspectMap(mapOf("a" to 1))
    inspectMap(mapOf("a" to 1,"b" to 2))
    inspectMap(mutableMapOf("a" to 1))
    println(sequenceOf<String>().toList())
    println((arrayListOf<Int>() + 1).single())
    println(hashSetOf<String>().isEmpty())
    println(hashMapOf<String,Int>().isEmpty())
    println(linkedSetOf<String>().isEmpty())
    println(linkedMapOf<String,Int>().isEmpty())
}
