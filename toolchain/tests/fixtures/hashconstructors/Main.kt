fun main() {
    val plain = HashMap<String, Int>(initialCapacity = 3, loadFactor = 0.75f)
    plain["a"] = 2
    val incoming = LinkedHashMap(original = plain)
    incoming["b"] = 5
    val keys = LinkedHashSet(elements = incoming.keys)
    val selected = HashSet<Int>(initialCapacity = 4)
    selected.addAll(incoming.values)
    println(keys.joinToString())
    println(selected.sum())
}
