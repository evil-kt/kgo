private fun split(text: String, width: Int) = text.chunked(width)

fun main() {
    println(split("abcdefg", 2))
    println(split("abc", 9))
    println(split("", 1))
    for (bad in listOf(0, -2)) {
        println(runCatching { split("abc", bad) }.isFailure)
        println(runCatching { "abc".windowed(1, bad) }.isFailure)
    }
}
