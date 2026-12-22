fun text(value: String) {
    println(value.length)
    println(value[1].code)
    println(value.substring(1,3))
    println(value.substring(2,3)[0].code)
    println(value.substring(0,2).length)
    println(value.substring(0,2).encodeToByteArray().joinToString())
    println(value.indexOf("乙"))
    println(value.lastIndexOf("乙"))
    println(value.indexOf("乙", 4))
    println(value.substringAfter("😀"))
    println(value.substringBeforeLast("乙"))
    println(value.take(3))
    println(value.dropLast(1))
    println(value.reversed())
    println(value.padStart(7, 'x'))
    println(value.toCharArray().map { it.code })
    println(value.substring(1,3).hashCode())
    for (c in value) println(c.code)
    println(value.encodeToByteArray(1,3).decodeToString())
    println(value.substring(1, 2)[0].isHighSurrogate())
}
fun main(){
    text("甲😀乙a乙")
    println('\uD83D'.code)
    println("\uD83D".length)
    println("\uD83D"[0].code)
    try { println(byteArrayOf(-1).decodeToString(throwOnInvalidSequence = true)) }
    catch (e: CharacterCodingException) { println("strict") }
}
