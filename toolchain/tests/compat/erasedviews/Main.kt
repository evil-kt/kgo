import kotlin.reflect.*

private class Bag(val size: Int) : Iterable<Int> {
    override fun iterator(): Iterator<Int> = (1..size).iterator()
}

private class Steps : Sequence<String> {
    override fun iterator() = listOf("x", "y").iterator()
}

private fun inspect(x: Any?) {
    println(x is Iterable<*>)
    println(Iterable::class.isInstance(x))
    println(x is Collection<*>)
    println(x is Iterator<*>)
    println(Iterator::class.isInstance(x))
    println(x is Sequence<*>)
    println(Sequence::class.isInstance(x))
    println(x is ListIterator<*>)
    println(ListIterator::class.isInstance(x))
    println((x as? Iterable<*>)?.toList())
    println((x as? Collection<*>)?.size)
    println((x as? Sequence<*>)?.toList())
}
fun main() {
    val list = mutableListOf(1, 2, 3)
    val bag = Bag(3)
    val sequence = sequenceOf(10, 20)
    inspect(null)
    inspect(list)
    inspect(list.iterator())
    inspect(list.listIterator())
    inspect(arrayOf(1, 2))
    inspect(intArrayOf(1, 2))
    inspect(bag)
    inspect(sequence)
    inspect(sequence.asIterable())
    inspect(Steps())
    inspect(emptySequence<String>())
    inspect(1..3)
    val erased: Any = bag
    if (erased is Iterable<*>) println(erased.first())
    println(Iterable::class.cast(bag) === bag)
    println(Iterable::class.cast(bag).last())
    println(Sequence::class.cast(sequence) === sequence)
    println(Sequence::class.cast(sequence).first())
    val iterator: Any = list.iterator()
    if (iterator is Iterator<*>) println(iterator.next())
    println(Iterator::class.cast(iterator).next())
    println((iterator as? Iterator<*>)?.next())
    val readOnly: Any = list
    if (readOnly is Collection<*>) println(readOnly.size)
    println((readOnly as Collection<*>) === list)
}
