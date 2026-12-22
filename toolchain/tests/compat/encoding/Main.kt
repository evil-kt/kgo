import kotlin.io.encoding.*
import kotlin.experimental.*

fun main() {
    val a="你好, Kotlin!".encodeToByteArray()
    println(Base64.encode(a))
    println(Base64.decode(Base64.encode(a)).decodeToString())
    val b=byteArrayOf(-1,-2,-3,-4)
    println(Base64.UrlSafe.encode(b))
    val codec=Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    println(codec.encode(b))
    println(codec.decode(codec.encode(b)).joinToString())
    val out=ByteArray(15)
    val count=Base64.encodeIntoByteArray(b,out,2)
    println(out.decodeToString(2,2+count))
    println(Base64.decodeIntoByteArray("YWJj",out))
    println(out.decodeToString(0,3))
    println(Base64.encodeToAppendable(b,StringBuilder("-")).toString())
    println(Base64.Mime.encode(ByteArray(81){it.toByte()}).lines().map {it.length})
    try { Base64.decode("bad") } catch(e:IllegalArgumentException){ println("invalid") }
    println(0x12.toByte() xor 0x32.toByte())
}
