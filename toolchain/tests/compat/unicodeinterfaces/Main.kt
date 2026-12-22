@file:OptIn(kotlin.text.unicode.ExperimentalUnicodeApi::class)
import kotlin.text.unicode.*

private class Points(private val data: String) : CodePointSequence {
    override fun iterator(): CodePointIterator = Scan(data)
}

private class Scan(source: String) : CodePointIterator {
    private val cursor = source.codePointIterator()
    override fun hasNext(): Boolean = cursor.hasNext()
    override fun next(): CodePoint = cursor.next()
}

private fun label(sequence: Sequence<CodePoint>) = "general"
private fun label(sequence: CodePointSequence) = "code points"
private fun item(iterator: Iterator<CodePoint>) = "iterator"
private fun item(iterator: CodePointIterator) = "point iterator"

private fun walk(seq: CodePointSequence) {
    println(label(seq))
    println(item(seq.iterator()))
    val generic: Sequence<CodePoint> = seq
    println(label(generic))
    println(item(generic.iterator()))
    println(seq.map { it.code }.toList())
    val cursor: CodePointIterator = seq.iterator()
    while (cursor.hasNext()) println(cursor.next().code)
    var result = 0
    for (point in seq) result += point.code
    println(result)
}

fun main() {
    val str = "a\uD83D\uDE03\u4E00"
    walk(str.asCodePointSequence())
    walk(Points(str))
    println(str.toCharArray().asCodePointSequence().iterator().next().code)
}
