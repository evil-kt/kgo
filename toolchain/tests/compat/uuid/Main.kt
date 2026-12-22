@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class, ExperimentalStdlibApi::class)
import kotlin.uuid.*

fun main() {
    val id = Uuid.parse("FFFFFFFF-0123-4567-89AB-cdef01234567")
    println(id)
    println(id.toHexString())
    println(id.toLongs { a,b -> a xor b })
    println(id.toULongs { x,y -> Uuid.fromULongs(x,y)==id })
    println(id.hashCode())
    val bytes=id.toByteArray()
    println(bytes.joinToString())
    println(Uuid.fromByteArray(bytes)==id)
    println(id > Uuid.NIL)
    println(Uuid.parseOrNull("invalid"))
    println(Uuid.random().toString()[14])
    val first=Uuid.generateV7()
    val second=Uuid.generateV7()
    println(first.toString()[14])
    println(second>first)
    println(Uuid.fromLongs(0L,0L))
}
