import kotlin.text.CharacterCodingException

private fun decode(vararg units: Int) {
    val bytes = ByteArray(units.size) { units[it].toByte() }
    println(bytes.decodeToString().map { it.code })
    println(runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.exceptionOrNull() is CharacterCodingException)
}

fun main() {
    decode(0xe1, 0x80, 0x7a)
    decode(0xed, 0xa0, 0x80, 0x61)
    decode(0xe0, 0x80, 0x80)
    decode(0xf0, 0x90, 0x80)
    decode(0xf4, 0x90, 0x81, 0x82)
    decode(0xef, 0xbf, 0xbd)
    decode(0x61, 0xe0, 0xa0, 0x7a)
    val a = "hello".encodeToByteArray()
    println(runCatching { a.decodeToString(startIndex = 10) }.exceptionOrNull() is IllegalArgumentException)
    println(runCatching { a.decodeToString(endIndex = 12) }.exceptionOrNull() is IndexOutOfBoundsException)
    println(runCatching { a.decodeToString(endIndex = -1) }.exceptionOrNull() is IllegalArgumentException)
    println(runCatching { "x".encodeToByteArray(10, 8) }.exceptionOrNull() is IndexOutOfBoundsException)
    println(runCatching { "hello".encodeToByteArray(4, 2) }.exceptionOrNull() is IllegalArgumentException)
}
