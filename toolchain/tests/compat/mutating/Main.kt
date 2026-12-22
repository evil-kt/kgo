fun grow(c:MutableCollection<Int>) {
    println(c.addAll(arrayOf(1,2,3)))
    println(c.addAll(emptyArray<Int>()))
    c += 4
    c += listOf(5,6,7)
    c += sequenceOf(8,9,10)
    println(c.toList())
    c -= 2
    c -= arrayOf(4,6,8)
    println(c.removeAll(listOf(77)))
    println(c.retainAll(sequenceOf(1,3,5,7)))
    println(c.toList())
}
fun filter(c:MutableIterable<Int>) {
    println(c.removeAll { it == 3 })
    println(c.retainAll { it < 6 })
}
fun main() {
    val l = mutableListOf<Int>()
    grow(l)
    filter(l)
    println(l)
    val set = linkedSetOf<Int>()
    grow(set)
    filter(set)
    println(set)
    val map = linkedMapOf(1 to 2, 2 to 3, 3 to 3, 4 to 7, 5 to 9)
    val values = map.values
    println(values.removeAll { it == 3 })
    println(map)
    println(values.retainAll(arrayOf(7,2)))
    println(map)
    println(l.addAll(arrayOf(7,8)))
    println(l.addAll(emptyArray<Int>()))
    println(l)
    val sub = l.slice(1..2)
    l[1] = 77
    println(sub)
    println(l.slice(9..2))
    val a:Collection<Int> = l
    println(a.count())
    println(a.containsAll(listOf(1,77)))
    val dest=linkedMapOf(0 to "zero")
    println(sequenceOf(1 to "one", 2 to "two").toMap(dest)===dest)
    println(dest)
}
