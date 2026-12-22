private var created = 0

private fun next(): Int = ++created

private enum class Caption(val title: String) {
    BASIC(listOf("x", "y").joinToString("+")),
    PLAIN("ok"),
    PREVIOUS(listOf(BASIC, PLAIN).joinToString("|") { it.name.lowercase() })
}

private enum class Code(val id: Int, val text: String) {
    FIRST(next(), listOf("a", "b").map { it.uppercase() }.joinToString("-")),
    SECOND(next(), if (created > 1) "two" else "one") {
        override fun label(): String = text + "!"
    };

    open fun label(): String = "$id:$text"
}

private enum class Length(val text: String, val size: Int) {
    VALUES(listOf("hi", "go").map { it + "!" });

    constructor(parts: List<String>) : this(parts.joinToString(""), parts.size)
}

fun main() {
    println(Caption.entries.map { it.title })
    println(Code.entries.map { it.label() })
    println(Code.valueOf("FIRST").text)
    println(Code.values().map { it.id })
    println(created)
    println(Length.VALUES.text)
    println(Length.VALUES.size)
}
