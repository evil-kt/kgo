@file:OptIn(kotlin.text.unicode.ExperimentalUnicodeApi::class)
import kotlin.text.unicode.*

fun main() {
    val high = '\uD83D'
    val low = '\uDE00'
    val a = high.toString() + low
    val b = "😀"
    println(a == b)
    println(a.length)
    println(a.hashCode() == b.hashCode())
    println(mapOf(a to "yes")[b])
    println(("$high$low").encodeToByteArray().contentEquals(b.encodeToByteArray()))
    println((low.toString() + high).map { it.code })
    val chars = b.toCharArray()
    try { chars.forEachCodePoint(1, 0) {} } catch (_: IndexOutOfBoundsException) { println("bounds") }
    try { chars.asCodePointSequence(1, 0) } catch (_: IllegalArgumentException) { println("order") }
    println("\u000077\u001e".toDoubleOrNull())
    println("\u200377\u2003".toDoubleOrNull())
    println("\u001f12.5f\u0000".toFloatOrNull())
}
