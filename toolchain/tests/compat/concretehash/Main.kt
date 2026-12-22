@file:Suppress("UNCHECKED_CAST")

private class Counts(initial: Int) : LinkedHashMap<String, Int>(initial) {
    fun count(key: String) { put(key, (get(key) ?: 0) + 1) }
}
private class Tags(source: Collection<String>) : LinkedHashSet<String>(source) {
    fun decorate(name: String) = add("[$name]")
}
private fun kind(value: Any?) {
    println(listOf(value is HashMap<*, *>, value is LinkedHashMap<*, *>,
        value is HashSet<*>, value is LinkedHashSet<*>))
}

private fun mapType(value: MutableMap<String, Int>) = "map"
private fun mapType(value: HashMap<String, Int>) = "hash"
private fun mapType(value: LinkedHashMap<String, Int>) = "linked"

fun main() {
    val plain = HashMap<String, Int>(24, 0.5f)
    println(plain.put("a",1))
    println(plain.put("a",2))
    println(plain["a"])
    val linked = LinkedHashMap(plain)
    linked.putAll(mapOf("b" to 3,"c" to 4))
    linked["b"] = 5
    println(linked)
    println(linked.remove("a"))
    println(linked.values)
    println(plain)
    val copy = HashSet(listOf(1,2,2,3))
    println(copy.toList().sorted())
    val entries = LinkedHashSet(listOf("c","b","c","a"))
    println(entries)
    println(entries.remove("a"))
    println(entries.add("d"))
    println(entries)
    val map = Counts(8)
    map.count("x")
    map.count("x")
    println(map.size)
    println(map["x"])
    val tags = Tags(listOf("a","b"))
    tags.decorate("z")
    println(tags.joinToString())
    val transformed = mutableListOf<String>()
    for ((key, value) in linked) transformed.add(key + value)
    for (name in entries) transformed.add(name)
    println(transformed)
    kind(plain)
    kind(linked)
    kind(copy)
    kind(entries)
    kind(map)
    kind(tags)
    kind(emptyMap<Int,Int>())
    kind(mapOf(1 to 2))
    kind(mutableMapOf<Int,Int>())
    kind(hashMapOf("k" to 1))
    kind(linkedMapOf("a" to 3))
    kind(emptySet<Int>())
    kind(setOf(1))
    kind(mutableSetOf<Int>())
    kind(hashSetOf(1))
    kind(linkedSetOf(1))
    kind(sequenceOf(1,2,3).toHashSet())
    kind(intArrayOf(2,4).toHashSet())
    kind(linked.keys)
    val raw: Any = plain
    println((raw as? LinkedHashMap<*, *>) == null)
    (raw as HashMap<String, Int>)["b"] = 43
    println(plain["b"])
    println(mapType(plain))
    println(mapType(linked))
    println(mapType(mutableMapOf()))
    println(runCatching { HashSet<Int>(-1) }.isFailure)
    println(runCatching { LinkedHashMap<Int, Int>(3, Float.NaN) }.isFailure)
}
