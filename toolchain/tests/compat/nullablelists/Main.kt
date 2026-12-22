@file:Suppress("UNCHECKED_CAST")

private fun edit(input: Any) {
    val projected = input as? MutableList<Any?>
    println(projected == null)
    if (projected != null) {
        println(projected)
        println(projected === input)
        projected[0] = 8
        projected.add(null)
        println(projected)
        println(projected.removeAt(1))
    }
}
fun main() {
    val original = mutableListOf<Int?>(1, null, 4)
    edit(original)
    println(original)
    edit(emptyList<Int>())
    val empty: List<String> = listOf()
    println((empty as? MutableList<String>) == null)
    val words = listOf<String?>(null)
    val erased: Any = words
    println((erased as List<*>)[0])
    println((erased as? ArrayList<String?>) == null)
    println((erased as MutableList<String?>).size)
    println(listOf(element = null as Int?))
    println(sequenceOf(element = null as String?).toList())
    println(mapOf(pair = null to 0))
    println(setOf(element = null as Int?))
}
