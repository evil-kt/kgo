import kotlin.reflect.*

private fun widened(source: IndexedValue<Int>): IndexedValue<Any> = source

private fun inspect(value: IndexedValue<*>) {
    val original: Any = value
    val dyn = IndexedValue::class.cast(original)
    println(value === dyn)
    println(value::class == IndexedValue::class)
    println(value == dyn)
    println(dyn)
}

fun main() {
    val first = IndexedValue(0, 42)
    println(first !== first.copy())
    println(first === widened(first))
    println(first == widened(first))
    inspect(first)
    val list = listOf("x", "y")
    val fromList = list.withIndex()
    val one = fromList.first()
    val two = fromList.first()
    println(listOf(one == two, one === two))
    inspect(one)
    for (entry in intArrayOf(1,2,3).withIndex()) {
        println(entry.copy(index = entry.index + 1))
    }
    val items = (0..3).asSequence().withIndex().toList()
    println(items.joinToString())
    println(items[0] === items[0])
    println(items.map { it === it.copy() })
    val iterator = list.iterator().withIndex()
    val (i, name) = iterator.next()
    println("$i=$name")
    println(iterator.next())
    val empty = listOf<IndexedValue<Int>>().firstOrNull()
    println(empty?.value)
    println("empty=$empty")
    val selected: IndexedValue<Int>? = items.firstOrNull()
    println("item=$selected")
    println((null as Any?) as? IndexedValue<*>)
}
