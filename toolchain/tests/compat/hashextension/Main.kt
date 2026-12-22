private class TrackingMap : LinkedHashMap<String, Int>(4) {
    var writes = 0
    var removes = 0
    override fun put(key: String, value: Int): Int? {
        writes++
        return super.put(key, value + 3)
    }
    override fun remove(key: String): Int? {
        removes++
        return super.remove(key)
    }
}

private class TrackingSet : HashSet<Int>() {
    var attempts = 0
    override fun add(element: Int): Boolean {
        attempts++
        return if (element < 0) false else super.add(element)
    }
}

private class IntCache : HashMap<Int,String>(mapOf(3 to "a",4 to "b"))

private fun edit(table: MutableMap<String, Int>) {
    println(table.put("x", 10))
    println(table.put("x", 12))
    table["y"] = 3
    println(table.remove("y"))
}

private fun add(set: MutableSet<Int>) {
    println(set.add(1))
    println(set.add(-2))
    println(set.addAll(listOf(-7, 4, 1)))
}

fun main() {
    val values = TrackingMap()
    edit(values)
    println(values.writes)
    println(values.removes)
    println(values)
    val items = TrackingSet()
    add(items)
    println(items.attempts)
    println(items.toList().sorted())
    val copy = IntCache()
    println(copy.getValue(4))
    println(copy.values.toList().sorted())
    println(HashMap::class.simpleName)
    println(LinkedHashMap::class.simpleName)
    println(HashSet::class.simpleName)
    println(LinkedHashSet::class.simpleName)
    val any: Any = linkedSetOf(1, 2)
    println(any::class.simpleName)
    println(HashSet::class.isInstance(any))
    println(LinkedHashSet::class.isInstance(any))
    println(LinkedHashMap::class.isInstance(hashMapOf("a" to 1)))
    println(HashSet::class.isInstance(mapOf("a" to 2).keys))
}
