@file:OptIn(ExperimentalUnsignedTypes::class, ExperimentalStdlibApi::class)

private fun probe(block: () -> Unit) {
    try {
        block()
        println("ok")
    } catch (_: IndexOutOfBoundsException) {
        println("index")
    } catch (_: IllegalArgumentException) {
        println("argument")
    }
}

fun main() {
    val chars = "hello".toCharArray()
    probe { chars.concatToString(2, -1) }
    probe { chars.concatToString(-1, 2) }
    probe { chars.concatToString(7, 8) }
    probe { String(chars, 2, -1) }
    probe { String(chars, 4, 2) }
    probe { "hello".toCharArray(3, 1) }
    probe { "hello".toCharArray(0, 6) }
    probe { "hello".toCharArray(chars, 4, 1, 3) }
    var attempts = 0
    probe { byteArrayOf(1).copyOf(-1) { ++attempts; 1 } }
    probe { ushortArrayOf(1u).copyOf(-1) { ++attempts; 2u } }
    probe { arrayOf("x").copyOf(-1) { ++attempts; "y" } }
    println(attempts)
}
