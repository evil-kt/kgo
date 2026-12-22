fun main() {
    val a = arrayOf(1,2,3)
    val l = listOf(-1, *a, 4)
    val m = mutableListOf(*a)
    val s = setOf(0, *a, 0, 2, 5)
    val seq = sequenceOf(0, *a, 6)
    val arr = arrayOf(*a, *a)
    val values: List<Any> = listOf("start", *a, 2L)
    a[0] = 99
    m[0] = -7
    println(l)
    println(m)
    println(s)
    println(seq.toList())
    println(arr.contentToString())
    println(values)
    val pairs = arrayOf("a" to 1, "b" to 2, "c" to 3)
    val map = mapOf("z" to 0, *pairs, "a" to 4)
    val mutable = mutableMapOf(*pairs)
    mutable["b"] = 7
    println(map)
    println(mutable)
    println(linkedMapOf(*pairs))
    println(hashMapOf(*pairs).getValue("b"))
    val empty = emptyArray<String>()
    println(listOf(*empty).size)
    println(mutableSetOf(*empty).size)
    val nullable = arrayOf<Int?>(null, 1, 2, null)
    println(listOfNotNull(*nullable))
    println(arrayListOf(0,*nullable,4))
    var order = ""
    fun mark(x: Int): Int { order += x; return x }
    fun pair(x: Int): Array<Int> { order += x; return arrayOf(x, x) }
    println(listOf(mark(1), *pair(2), mark(3), *pair(4), mark(5)))
    println(order)
}
