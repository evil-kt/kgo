private var created = 0
private class Box<out T>(val value: T) {
    init { created++ }
}
private class Both<out T>(val left: T, val right: T)

private fun consume(it: Iterator<*>): Any? = it.next()
private fun previous(it: Box<ListIterator<*>>): Any? = it.value.previous()
private fun <T> describe(data: Both<Collection<T>>) {
    println(data.left.size + data.right.size)
    println(data.left.firstOrNull())
}
private fun <T> nested(values: Both<List<T>>) = describe(values)

fun main() {
    val source = mutableListOf(4, 5, 6)
    val typed = Box<List<Int>>(source)
    val wider: Box<Collection<Int>> = typed
    println(typed === wider)
    println(typed == wider)
    println(wider.value === source)
    println(created)
    source.add(9)
    println(wider.value)
    nested(Both(source, listOf(8)))
    val it = source.listIterator()
    val position = Box<ListIterator<Int>>(it)
    println(consume(it))
    println(it.next())
    println(previous(position))
    println(it.nextIndex())
    println(it.next())
    val copy: Box<Any?> = Box(31)
    println(copy.value)
    val out: Sequence<*> = sequenceOf(3, 2, 1)
    println(out.toList())
}
