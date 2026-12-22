private interface Transform {
    fun <T> apply(items: List<T>): List<T>
    fun <T> choose(first: T, second: T): T
}

private open class Keep : Transform {
    override fun <T> apply(items: List<T>): List<T> = items
    override fun <T> choose(first: T, second: T): T = first
}

private class Flip : Keep() {
    override fun <T> apply(items: List<T>): List<T> = super.apply(items).reversed()
    override fun <T> choose(first: T, second: T): T = second
}

private class Inherit : Keep()

private abstract class Normalizer {
    abstract fun <T: Comparable<T>> Collection<T>.normalize(): List<T>
    private fun <T> copy(items: List<T>): List<T> = items.toList()
    fun render(values: List<Int>): List<Int> = copy(values).normalize()
    fun <T: Comparable<T>> both(items: Collection<T>): Pair<List<T>,List<Int>> =
        items.normalize() to listOf(3, 1, 9).normalize()
}

private class Ascending: Normalizer() {
    override fun <T: Comparable<T>> Collection<T>.normalize(): List<T> = sorted()
}

private class Original: Normalizer() {
    override fun <T: Comparable<T>> Collection<T>.normalize(): List<T> = toList()
}

private fun <T> forward(op: Transform, a: T, b: T): T = op.choose(a,b)
private fun <T> twice(op: Transform, a: T, b: T): T = forward(op, forward(op, a, b), b)

private fun check(op: Transform) {
    println(op.apply(listOf("a", "b", "c")))
    println(op.apply(listOf(2, 3, 4)))
    println(op.apply(listOf("last", null)))
    println(op.choose(2, 8))
    println(twice(op, "a", "b"))
    println(twice(op, 17L, 9L))
}

private fun compare(n: Normalizer) {
    println(n.both(listOf("z", "h", "r")))
    println(n.both(listOf(12L, 9L)))
    println(n.render(listOf(2, 7, 4)))
}

fun main() {
    check(Keep())
    check(Flip())
    check(Inherit())
    compare(Ascending())
    compare(Original())
}
