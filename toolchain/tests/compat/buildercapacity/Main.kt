private class Large(override val length: Int) : CharSequence {
    override fun get(index: Int): Char = error("unexpected element read")
    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = error("unexpected slice")
}

fun main() {
    val b = StringBuilder(3)
    b.append("a😀")
    println("$b/${b.capacity()}/${b.length}")
    b.append('x')
    println(b.capacity())
    b.trimToSize()
    println(b.capacity())
    b.setLength(2)
    b.setLength(4)
    println(b.map { it.code })
    val sink: Appendable = b
    println(sink === b)
    println(sink.append("ok") === b)
    println(b.clear().append("あ😀ß").reverse())
    println(b.capacity())
    val text: CharSequence = b
    println(text.length)
    println(text[1].code)
    println(b.clear().append("xy").append(text))
    // Keep the JDK reference on the same code path as the common test.
    // A JDK builder which previously held wide characters uses a different
    // internal encoding and can throw an index error on this exact overflow.
    val full = StringBuilder("a".repeat(20))
    val max = Large(Int.MAX_VALUE - full.length + 1)
    try { full.append(max) } catch (_: Error) { println("append overflow") }
    try { full.insert(0, max) } catch (_: Error) { println("insert overflow") }
    println(full)
    println(StringBuilder("𝄞").capacity())
}
