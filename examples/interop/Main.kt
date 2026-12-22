import go.interop.local.demo.greeting.formatOrThrow
import go.interop.local.demo.greeting.person
import go.interop.local.demo.greeting.words

class Guest(private val name: String) {
    fun display(): String = name
}

fun fromGo(name: String): String {
    val labels = words()
    return formatOrThrow<String>(person(name)) { value ->
        (labels["hello"] + ", " + value) to null
    }
}

fun fromKotlin(name: String): String =
    formatOrThrow<String>(Guest(name)) { it.uppercase() to null }

fun main() {
    println(fromGo("Ada"))
    println(fromKotlin("Kotlin"))
}
