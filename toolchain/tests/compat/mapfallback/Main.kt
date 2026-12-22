@file:OptIn(ExperimentalStdlibApi::class)
fun main() {
    var defaults = 0
    val n = mapOf(1 to null)
    println(n.getOrElse(1) { defaults++; "value" })
    println(n.getOrElseIfNull(1) { defaults++; "ifNull" })
    println(n.getOrElseIfMissing(1) { defaults++; "ifMissing" })
    println(n.getOrElseIfMissing(2) { defaults++; "missing" })
    println(defaults)
    val ints = mapOf("x" to 5)
    println(ints.getOrElseIfMissing("x") { ints["y"] })
    println(ints.getOrElseIfMissing("y") { ints["z"] })
    fun <T> pair(entry: Map.Entry<T,T>): List<T> = listOf(entry.key, entry.value)
    println(ints.flatMap { pair(it) })
    println(ints.flatMap(::pair))
    val copy: MutableMap<String?,Int?> = ints.toMutableMap()
    copy[null] = null
    println(copy)
    println(ints)
}
