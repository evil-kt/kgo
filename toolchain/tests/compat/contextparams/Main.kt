class Prefix(val text: String)
class Offset(val amount: Int)

context(p: Prefix, offset: Offset)
fun render(n: Int): String = p.text + (offset.amount + n)

context(p: Prefix)
fun Int.formatted(): String = p.text + this

context(prefix: Prefix)
fun label(): String = contextOf<Prefix>().text

fun main() {
    val prefix = Prefix("#")
    context(prefix, Offset(7)) {
        println(render(5))
        println(9.formatted())
        println(label())
    }
    println(context(Prefix("!")) { label() })
    println(context(1, "x", true) { contextOf<String>() + contextOf<Int>() })
    context(1, "ok", true, 2L, 3.0, Prefix("picked")) { println(label()) }
}
