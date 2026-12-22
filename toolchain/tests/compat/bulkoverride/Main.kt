class Names : AbstractMutableList<String>() {
    private val items = mutableListOf<String>()
    override val size: Int get() = items.size
    override fun get(index: Int) = items[index]
    override fun set(index: Int, element: String) = items.set(index, element)
    override fun add(index: Int, element: String) { items.add(index, element) }
    override fun removeAt(index: Int) = items.removeAt(index)
    override fun containsAll(elements: Collection<String>): Boolean {
        println("containsAll")
        return items.containsAll(elements)
    }
    override fun removeAll(elements: Collection<String>): Boolean {
        println("removeAll")
        return items.removeAll(elements)
    }
}
private fun throughList(xs: MutableList<String>) {
    println(xs.containsAll(setOf("a")))
    println(xs.removeAll(listOf("x")))
}
fun main() {
    val names = Names()
    names.addAll(listOf("a", "x", "b", "x"))
    println(names.containsAll(listOf("a")))
    println(names.removeAll(listOf("b")))
    throughList(names)
    println(names)
}
