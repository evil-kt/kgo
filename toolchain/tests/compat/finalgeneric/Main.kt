open class Base(private val seed: Int) {
    open fun adjust(value: Int): Int = seed + value
    fun <T> combine(input: T, transform: (T, Int) -> String): String =
        transform(input, adjust(seed))
    fun <T> id(value: T): T = value
}

class Child : Base(6) {
    override fun adjust(value: Int) = super.adjust(value) + 5
}

fun main() {
    val child = Child()
    val parent: Base = child
    println(parent.combine("x") { v, n -> v + n })
    println(child.combine(3) { x, n -> (n * x).toString() })
    println(parent.id(87))
    println(child.id("child"))
    println(Base(4).combine(true) { x, n -> "$x/$n" })
}
