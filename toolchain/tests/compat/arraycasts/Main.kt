@file:Suppress("UNCHECKED_CAST")

private fun test(x: Any?) {
    println(x is Array<*>)
    println(x is Array<*>?)
    println(x is IntArray)
    println((x as? IntArray)?.contentToString())
    println((x as? Array<*>)?.contentToString())
    println((x as? Array<String>)?.firstOrNull())
    println((x as? Array<Int>)?.firstOrNull())
}
fun main() {
    test(arrayOf("first", "two"))
    test(arrayOf(1, 2))
    test(emptyArray<Int>())
    test(intArrayOf(1, 2))
    test(listOf(8))
    test(null)
    val nested: Any = arrayOf(arrayOf(2, 3))
    println((nested as? Array<Array<*>>)?.get(0)?.get(0))
    println(nested as? Array<Array<String>> == null)
    val nullable: Any = arrayOf<Int?>(null, 2)
    println((nullable as Array<Int>).contentToString())
    val xs = arrayOf(1, 2)
    val any: Any = xs
    if (any is Array<*>) {
        println(any.size)
        println(any[0])
        println(any === xs)
    }
    val projected = any as Array<out Number>
    println(projected[1].toInt())
    val global = any as Array<Any?>
    global[0] = 9
    println(xs[0])
    println(global === any)
    println((any as? Array<String>) == null)
}
