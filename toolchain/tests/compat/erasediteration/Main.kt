@file:Suppress("UNCHECKED_CAST")

import kotlin.reflect.*

private class LazyValues : Sequence<Int> {
    var opened = 0
    override fun iterator(): Iterator<Int> {
        opened++
        return listOf(2, 4).iterator()
    }
}

private fun checkIterator(value: Any) {
    println(value is Iterator<*>)
    println(value is ListIterator<*>)
    println(Iterator::class.isInstance(value))
    println(ListIterator::class.isInstance(value))
    val it = value as? Iterator<*>
    println(it === value)
    println(it?.next())
}

fun main() {
    val values = mutableListOf("one", "two", "three")
    val raw: Any = values
    val projected = raw as MutableCollection<*>
    println(projected === raw)
    val src: Any = values.listIterator()
    checkIterator(src)
    println((src as ListIterator<*>).previous())
    val mutable = src as MutableListIterator<*>
    println(mutable.next())
    mutable.remove()
    println(values)
    println(mutable.nextIndex())
    println((src as? MutableIterator<*>)?.next())
    println((src as ListIterator<*>).previous())
    println(ListIterator::class.cast(src).next())
    println(projected.size)
    projected.clear()
    println(values.isEmpty())
    val numbers: Any = setOf(2, 4)
    println((numbers as Collection<*>).toList())
    val gen = LazyValues()
    val any: Any = gen
    val widened = any as? Sequence<*>
    println(widened === any)
    println(gen.opened)
    println(Sequence::class.isInstance(gen))
    println(gen.opened)
    println(widened?.toList())
    println(gen.opened)
    val once: Any = sequenceOf(4, 5).constrainOnce()
    val checked = once as Sequence<*>
    println(checked.toList())
    try { println((once as Sequence<Int>).toList()) } catch (e: IllegalStateException) { println("once") }
    checkIterator((1..3).iterator())
    checkIterator(intArrayOf(3).iterator())
    checkIterator(listOf(4, 5).iterator())
    checkIterator(arrayOf(7).iterator())
    checkIterator(sequenceOf(8).iterator())
    checkIterator(setOf(9).iterator())
    val may: Any? = null
    println(may is Iterator<*>?)
    println(may is Sequence<*>?)
    println(may is Collection<*>?)
    println(may as? Collection<*>)
    try { println((arrayOf(3) as Any as Iterable<*>).toList()) } catch (e: ClassCastException) { println("array") }
}
