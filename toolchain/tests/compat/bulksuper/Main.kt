private class Names : AbstractMutableList<String>() {
    private val items = mutableListOf<String>()
    override val size get() = items.size
    override fun get(index: Int) = items[index]
    override fun set(index: Int, element: String) = items.set(index, element)
    override fun add(index: Int, element: String) { items.add(index, element) }
    override fun removeAt(index: Int) = items.removeAt(index)
    override fun containsAll(elements: Collection<String>): Boolean {
        println("contains " + elements.size)
        return super.containsAll(elements)
    }
    override fun addAll(index: Int, elements: Collection<String>): Boolean {
        println("insert " + index)
        return super.addAll(index, elements)
    }
    override fun removeAll(elements: Collection<String>): Boolean {
        println("remove " + elements.size)
        return super.removeAll(elements)
    }
}
private class Index : AbstractMutableMap<String,Int>() {
    private val store = mutableMapOf<String,Int>()
    override val entries: MutableSet<MutableMap.MutableEntry<String, Int>> get() = store.entries
    override fun put(key: String, value: Int): Int? = store.put(key,value)
    override fun containsValue(value: Int): Boolean {
        println("includes " + value)
        return super.containsValue(value)
    }
    override fun putAll(from: Map<out String, Int>) {
        println("put " + from.size)
        super.putAll(from)
    }
}
fun main() {
    val names: MutableList<String> = Names()
    println(names.addAll(0, listOf("a","b","c")))
    println(names.containsAll(setOf("a","b")))
    println(names.removeAll(listOf("a","c")))
    println(names)
    val index: MutableMap<String, Int> = Index()
    index.putAll(mapOf("a" to 1, "b" to 2))
    println(index)
    println(index.containsValue(1))
    println(index.containsValue(3))
}
