@file:Suppress("DEPRECATION_ERROR")
@file:OptIn(ExperimentalUnsignedTypes::class)
import kotlin.text.CASE_INSENSITIVE_ORDER as ignoreCaseOrder
import kotlin.text.subSequence as segment

fun main() {
    val a = intArrayOf(3,7,2,5,1)
    a.sort(fromIndex = 2)
    println(a.contentToString())
    a.sort(toIndex = 4)
    println(a.contentToString())
    val b = arrayOf("z","c","b","a","d")
    b.sort(toIndex = 3)
    println(b.contentToString())
    val c = ubyteArrayOf(8u, 5u, 1u)
    c.sort(fromIndex = 1)
    println(c.contentToString())
    println("abc".encodeToByteArray(endIndex = 2).decodeToString(endIndex = 1))
    val content: CharSequence? = "go"
    println(content contentEquals "go")
    println(String.ignoreCaseOrder.compare("TEST", "test"))
    println("hello".segment(start = 1, end = 4))
    val start: Byte = 2
    println(start.rangeTo(other = 4).toList())
    println(3L.rangeUntil(other = 6.toShort()).toList())
    println(4.toUShort().rangeTo(other = 6.toUShort()).toList())
}
