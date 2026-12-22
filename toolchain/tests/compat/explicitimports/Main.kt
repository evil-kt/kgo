@file:OptIn(ExperimentalUnsignedTypes::class)
import kotlin.collections.asSequence as toLazy
import kotlin.collections.zip as together
import kotlin.collections.sumOf as total
import kotlin.collections.contentToString as show
import kotlin.collections.map as transform
import kotlin.collections.copyOf as snapshot
import kotlin.collections.fold as reduceFrom
import kotlin.collections.minOf as smallest
import kotlin.collections.maxOrNull as biggest
import kotlin.collections.groupBy as group
import kotlin.collections.plus as concatenate
import kotlin.text.encodeToByteArray as utf8
import kotlin.text.decodeToString as utf8Text
import kotlin.text.uppercase as caps
import kotlin.text.lowercase as lower

fun main() {
    val a = intArrayOf(3, 7, 4, 2)
    println(a.together(other = intArrayOf(1, 2, 3, 4)) { x,y -> x + y })
    println(a.total { x -> x.toLong() })
    println(a.snapshot(2).concatenate(5).show())
    println(a.transform { it + 1 })
    println(a.reduceFrom(3) { x,y -> x + y })
    println(a.toLazy().take(2).toList())
    println(a.group { it % 2 })
    println(a.smallest { it.toDouble() })
    val words = arrayOf("Go","Kotlin")
    println(words.transform { it.caps() })
    println(words.toLazy().joinToString())
    println(ubyteArrayOf(1u, 2u).snapshot().show())
    println(floatArrayOf(1f, 3f, -2f).biggest())
    println("Hello".utf8().utf8Text().lower())
}
