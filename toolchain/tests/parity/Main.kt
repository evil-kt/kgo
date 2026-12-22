const val edge = 2147483647 + 1
const val shifted = 1 shl 40

fun next(n: Int): Int = n + 1
fun shift(k: Int): Int = 1 shl k
fun logical(n: Int, k: Int): Int = n ushr k
fun mul(n: Int): Int = n * 2
fun narrow(n: Long): Int = n.toInt()
fun fromFloat(n: Double): Int = n.toInt()
fun div(n: Int): Int = n / -1
fun increment(value: Int): Int {
    var n = value
    n++
    return n
}

fun utf16(text: String) {
    println(text.length)
    println(text[0].code)
    println(text[1].code)
    println(text[2].code)
    println(text[3].code)
}

fun main() {
    println(edge)
    println(shifted)
    println(next(2147483647))
    println(shift(40))
    println(Int.SIZE_BITS)
    println(Int.SIZE_BYTES)
    println(Int.MIN_VALUE)
    println(Int.MAX_VALUE)
    println(logical(-1, 1))
    println(logical(-1, 32))
    println(mul(2147483647))
    println(narrow(4294967297L))
    println(fromFloat(1.0e20))
    println(div(Int.MIN_VALUE))
    println(increment(Int.MAX_VALUE))
    utf16("你😀好")
}
