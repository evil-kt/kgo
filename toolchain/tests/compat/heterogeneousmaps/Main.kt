private class Store<T> : LinkedHashMap<String, T>()

private fun <T> insert(map: MutableMap<Any, T>, key: Any, item: T): T? = map.put(key, item)

private fun <T> direct(map: Store<T>, item: T): T? = map.put("k", item)

fun main() {
    val m = linkedMapOf<Any, Any>()
    m.put("a", 1)
    m.put(m, m)
    println(m)
    val other = buildMap<Any, Any> {
        put(3, "start")
        put(this, this)
    }
    println(other)
    val a = mutableMapOf<Any, Any>()
    println(a.put("first", listOf(1, 2)))
    println(a.put("first", setOf(3)))
    println(a.remove("first"))
    val b = linkedMapOf<Any, String?>()
    println(insert(b, intArrayOf(1), "A"))
    println(insert(b, 2, null))
    println(b.values)
    val c = Store<Any>()
    println(c.put("k", listOf("X")))
    println(direct(c, 2))
    println(c["k"])
    val d = Store<Int?>()
    println(direct(d, 9))
    println(direct(d, null))
    println(d.keys)
}
