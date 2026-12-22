import go.example.org.scalars.foreign.*
import kotlin.go.*

private fun overflow(f: () -> Unit) {
    try {
        f()
        error("expected an out-of-range Go integer")
    } catch (_: ArithmeticException) {
    }
}

private fun invalidChar(f: () -> Unit) {
    try {
        f()
        error("expected an out-of-range Go rune")
    } catch (_: IllegalArgumentException) {
    }
}

fun main() {
    check(echo(Int.MIN_VALUE) == Int.MIN_VALUE)
    check(echo(Int.MAX_VALUE) == Int.MAX_VALUE)
    check("😀".runes().single() == 0x1f600)
    check("😀".runeCount() == 1 && "😀".length == 2)
    invalidChar { astral().code }
    val chars = symbols()
    invalidChar { chars[0].code }
    val list: List<Char> = chars
    invalidChar { list.first().code }
    if (nativeBits() > 32) {
        overflow { wide() }
        overflow { wideUnsigned() }
        overflow { val (_, i) = both(); echo(i) }
        overflow { newItem().count }
        overflow { invoke { it + 0 } }
        val data = values()
        val view: List<Int> = data
        check(view[0] == 0)
        overflow { data[1] }
        change(data)
        overflow { view[0] }
        data[0] = 42
        check(view[0] == 42)
    }
    println("scalar boundaries ok")
}
