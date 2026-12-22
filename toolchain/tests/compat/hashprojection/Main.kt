@file:Suppress("UNCHECKED_CAST", "USELESS_CAST")

private fun read(m: Map<*, *>) {
    println(m["n"])
    println(m[1])
    println(m[1L])
    println(m.size)
}

fun main() {
    val numbers = mutableMapOf("n" to 3)
    val wide: Map<String, Number> = numbers
    val opaque: Any = numbers
    val erased = opaque as Map<*, *>
    read(erased)
    println(erased === numbers)
    println(wide == numbers)
    println(wide === numbers)
    numbers["m"] = 7
    println(wide["m"])
    val nullable = numbers as MutableMap<String?, Int?>
    nullable["n"] = 9
    println(numbers["n"])
    println(nullable.remove("m"))
    println(numbers)
    val set = mutableSetOf(1, 2)
    val view: Set<Number> = set
    set += 3
    println(view.toList())
    println(view == set)
    println(view === set)
    val asAny: Any = set
    println((asAny as Set<*>).size)
    println(asAny as? Map<*, *>)
    val pair = arrayOf<Any>(byteArrayOf(-1), ubyteArrayOf(255u))
    println(pair.contentDeepToString())
    println((pair[0] as ByteArray).first())
    println((pair[1] as UByteArray).first())
    println(pair[0] is UByteArray)
    println(pair[1] is ByteArray)
}
