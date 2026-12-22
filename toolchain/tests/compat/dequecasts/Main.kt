import kotlin.reflect.*

private fun inspect(value: Any?) {
    println(listOf(value is ArrayDeque<*>, value is AbstractMutableList<*>, value is AbstractList<*>))
    println(listOf(ArrayDeque::class.isInstance(value), AbstractMutableList::class.isInstance(value),
        AbstractList::class.isInstance(value)))
    println((value as? ArrayDeque<*>)?.size)
}

fun main() {
    val queue = ArrayDeque(listOf(1, 2, 3, 4))
    queue.removeFirst()
    queue.addLast(5)
    val erased: Any = queue
    val other = erased as ArrayDeque<*>
    val token = ArrayDeque::class.cast(erased)
    val base = AbstractMutableList::class.cast(erased)
    println(listOf(other === queue, queue === token, token === base))
    println(listOf(other.first(), token.last(), base.first(), other.joinToString()))
    println(other.removeFirst())
    println(token.removeLast())
    println(queue.toList())
    queue.addLast(7)
    println(other.toArray().contentToString())
    val range = other.subList(1, 3)
    println(range.removeAt(0))
    println(queue.toList())
    val cursor = other.listIterator()
    println(cursor.next())
    cursor.remove()
    println(queue.toList())
    println(base.removeAt(0))
    println(token.removeFirstOrNull())
    println(other.size)
    queue.addLast(13)
    println(token.first())
    val words: Any = ArrayDeque(listOf<String?>(null, "x"))
    val projected = words as ArrayDeque<*>
    println(projected.removeFirst())
    println(projected.removeFirstOrNull())
    inspect(null)
    inspect(erased)
    inspect(listOf("ok"))
    inspect(arrayListOf(1, 2))
    inspect(setOf(1))
    other.clear()
    println(queue.isEmpty())
}
