package flags

private var created = 0
private fun observe(value: Int): Int {
    created++
    return value
}

enum class Flag(val code: Int) {
    RED(observe(3)), BLUE(observe(8));
    val offset = code + 1
    fun score() = code + offset
}

fun count() = created
