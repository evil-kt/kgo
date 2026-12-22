private fun <T> cycle(map: MutableMap<String, T>, first: T, second: T) {
    println(map.put("test", first))
    println(map.put("test", second))
    println(map.remove("test"))
    println(map.remove("test"))
}

private class Lookup : HashMap<String, Int>() {
    var touched = 0
    override fun get(key: String): Int? = if (key == "virtual") 404 else super.get(key)
    override fun containsKey(key: String): Boolean = key == "virtual" || super.containsKey(key)
    override fun put(key: String, value: Int): Int? {
        touched++
        super.put(key, value)
        return -value
    }
    override fun remove(key: String): Int? {
        touched++
        super.remove(key)
        return -100
    }
    override fun clear() {
        touched++
        super.clear()
    }
}
private fun change(map: MutableMap<String, Int>) {
    println(map.put("one", 7))
    println(map["one"])
    println(map["virtual"])
    println("virtual" in map)
    println(map.remove("one"))
    map["two"] = 9
    println(map.size)
    map.clear()
    println(map.isEmpty())
}
fun main() {
    cycle(hashMapOf(), 0, 8)
    cycle(hashMapOf<String, Int?>(), 3, null)
    cycle(linkedMapOf<String, String?>(), "", "last")
    cycle(linkedMapOf<String, List<Int>>(), listOf(1), listOf(2))
    val lookup = Lookup()
    change(lookup)
    println(lookup.touched)
    val maybe: Any = linkedMapOf(1 to "x")
    println(maybe is HashMap<*, *>)
    println(maybe is LinkedHashSet<*>)
    val view: Map<*, *> = maybe as Map<*, *>
    println(view is LinkedHashMap<*, *>)
    println(view === maybe)
}
