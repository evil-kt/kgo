private fun traits(v: Any) = "${v is List<*>}/${v is ArrayList<*>}/${v is RandomAccess}"
private class Names(capacity: Int) : ArrayList<String>(capacity) {
    fun appendName(name: String) { add(name) }
}
private class Copied(items: Collection<Int>) : ArrayList<Int>(items)
fun main() {
    val items: ArrayList<Int> = arrayListOf(1, 3)
    val marker: RandomAccess = items
    println(traits(marker))
    println(traits(listOf(1, 2)))
    println(traits(emptyList<Int>()))
    println(traits(mutableListOf<Int>()))
    items.ensureCapacity(-1)
    items.ensureCapacity(8)
    items.add(index = 1, element = 2)
    items.addAll(listOf(5, 4))
    items.trimToSize()
    val copy = ArrayList(items)
    val view: MutableList<Int> = items
    view[2] = 7
    println(items)
    println(copy)
    println(items === view)
    val bits = arrayListOf(*arrayOf(1, 2), 3)
    val walk = bits.listIterator()
    println(walk.next())
    walk.add(9)
    println(bits)
    var total = 0
    for (x in copy) total += x
    println(total)
    println(ArrayList(setOf(1, 2)).toList())
    println(ArrayList<Int>().isEmpty())
    try { ArrayList<Int>(-1) } catch (_: IllegalArgumentException) { println("invalid") }
    val names = Names(3)
    names.appendName("a")
    println(names[0])
    println(Copied(items).size)
}
