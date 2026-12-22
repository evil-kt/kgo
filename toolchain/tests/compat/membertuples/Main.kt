private interface Store<T> {
    fun item(): Pair<T, String>
    fun backup(): Pair<T, String> = item()
    fun snapshot(): Triple<T, T, Int>
}

private class Box<T>(private val value: Pair<T, String>, private val history: Triple<T, T, Int>) : Store<T> {
    override fun item(): Pair<T, String> = value
    override fun snapshot(): Triple<T, T, Int> = history
    fun optional(present: Boolean): Pair<T, String>? = if (present) value else null
    @Throws(IllegalArgumentException::class)
    fun checked(present: Boolean): Pair<T, String> {
        require(present)
        return value
    }
}

private open class Root(private val origin: Pair<Int, String>) {
    open fun item(): Pair<Int, String> = origin
    fun again(): Pair<Int, String> = item()
}

private class Child(origin: Pair<Int, String>, private val replacement: Pair<Int, String>) : Root(origin) {
    override fun item(): Pair<Int, String> = replacement
    fun previous(): Pair<Int, String> = super.item()
}

private object Shared {
    val origin = 17 to "origin"
    fun read(): Pair<Int, String> = origin
}

private class Collision(private val existing: Pair<Int, String>) {
    fun item(): Pair<Int, String> = existing
    fun kgoItemTuple(): Int = 41
}

private class Factory {
    companion object : Store<Int> {
        private val pair = 7 to "seven"
        private val triple = Triple(7, 9, 11)
        override fun item(): Pair<Int, String> = pair
        override fun snapshot(): Triple<Int, Int, Int> = triple
        fun <T> echo(value: Pair<T, String>): Pair<T, String> = value
    }
    fun <T> pass(value: Pair<T, String>): Pair<T, String> = value
}

private fun read(source: Store<Int>): Pair<Int, String> = source.item()

fun main() {
    val first = 5 to "a"
    val second = 6 to "b"
    val history = Triple(5, 6, 1)
    val box = Box(first, history)
    val store: Store<Int> = box
    println(listOf(box.item() === first, read(box) === first, store.item() === first))
    println(listOf(box.backup() === first, store.backup() === first))
    println(listOf(box.snapshot() === history, store.snapshot() === history))
    println(listOf(box.optional(true) === first, box.optional(false) == null))
    println(box.checked(true) === first)
    val readMethod = store::item
    println(readMethod() === first)
    val obj = Child(first, second)
    val base: Root = obj
    println(listOf(obj.item() === second, base.item() === second, base.again() === second))
    println(obj.previous() === first)
    println(Shared.read() === Shared.origin)
    val collision = Collision(first)
    println(collision.item() === first)
    println(collision.kgoItemTuple())
    val factory: Store<Int> = Factory
    println(factory.item() === Factory.item())
    println(factory.backup() === factory.item())
    println(Factory.snapshot() === factory.snapshot())
    println(Factory.echo(first) === first)
    println(Factory().pass(second) === second)
}
