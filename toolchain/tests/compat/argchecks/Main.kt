fun main() {
    val vowels = charArrayOf('i', 'o')
    println("aoi.xt".trimStart('a', *vowels, '.'))
    println("xiiaai".trim(*vowels))
    println("1i2o3".split(*vowels))
    val separators = arrayOf(" and ", " or ")
    println("a and b or c, d".split(*separators, ", "))
    val seq: CharSequence? = StringBuilder("a and b or c")
    println("text = $seq")
    println(seq!!.splitToSequence(*separators).toList())
    val none: CharSequence? = null
    println("empty = $none")
    val signed = intArrayOf(0, 2)
    val unsigned = ulongArrayOf(1u, 2u)
    try { println(signed[-1]) } catch (_: IndexOutOfBoundsException) { println("read") }
    try { println(unsigned.elementAt(-1)) } catch (_: IndexOutOfBoundsException) { println("read-unsigned") }
    var state = 0
    try { signed[-1] = ++state } catch (_: IndexOutOfBoundsException) { println("wrote $state") }
}
