private fun Boolean.Companion.select(flag: Boolean) = if (flag) "yes" else "no"
private fun Int.Companion.limit() = MAX_VALUE
fun main() {
    println(Boolean.select(true))
    val instance = Boolean.Companion
    println(Boolean === instance)
    println(instance.select(false))
    println(Int.limit())
    println(Int.Companion === Int)
    println(Char.Companion === Char)
    println(String.Companion === String)
    println(Enum.Companion === Enum)
}
