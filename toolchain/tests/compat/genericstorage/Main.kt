import kotlin.reflect.typeOf

private class Decoder<T: Any>(val read: (String) -> T, val maybe: (String) -> T?) {
    val observed = mutableListOf<T?>()
    fun append(text: String): T? {
        val item = maybe(text)
        observed.add(item)
        return item
    }
    fun check(text: String): Boolean = read(text) == maybe(text)
}

private fun <T : Any> exercise(
    strict: (String) -> T, safe: (String) -> T?,
    block: Decoder<T>.() -> Unit
) {
    Decoder(strict, safe).block()
}

fun main() {
    val direct = Decoder<Int>({ it.toInt() }, { it.toIntOrNull() })
    println(direct.check("11"))
    println(direct.append("invalid"))
    println(direct.append("42"))
    println(direct.observed)
    exercise({ it.toLong() }, { it.toLongOrNull() }) {
        println(check("19"))
        println(append("999"))
        println(append("--13"))
        println(observed)
    }
    val floating = Decoder({ it.toDouble() }, { it.toDoubleOrNull() })
    println(floating.append("0.5"))
    println(floating.append("no"))
    println(floating.observed)
    println(direct::class.simpleName)
    println(direct::class == floating::class)
    println(typeOf<Decoder<Int>>().arguments.first().type?.classifier == Int::class)
}
