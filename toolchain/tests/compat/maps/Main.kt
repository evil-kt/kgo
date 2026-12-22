fun main() {
    val p = "c" to 3
    val m = mutableMapOf("b" to 2, p)
    val keys = m.keys
    val entries = m.entries
    m["a"] = 1
    println(keys)
    println(entries)
    println(entries.map { it.toPair() })
    val d = m.withDefault { it.length * 10 }
    println(d.getValue("zz"))
    println(d["zz"])
    println("zz" in m)
    d["x"] = 8
    println(m)
    m += "f" to 4
    m -= "a"
    println(keys)
    println(entries)
    println(d.withDefault { 99 }.getValue("missing"))
    val n = mutableMapOf<String,Int?>("a" to null)
    println(n.getOrElse("a") { 42 })
    println(n.getOrPut("a") { 17 })
    println(n)
    println(n.getOrPut("b") { null })
    println(n)
    println(m.containsValue(3))
    println(m.mapValuesTo(mutableMapOf()) { it.value * 2 })
    println(m.filterTo(mutableMapOf()) { it.value % 2 == 0 })
    println(m.firstNotNullOf { if(it.value > 4) it.key else null })
    println(m.asIterable().toList())
    m.clear()
    println(keys.size)
    println(entries.isEmpty())
}
