@file:OptIn(ExperimentalUnsignedTypes::class)
import kotlin.enums.enumEntries

enum class Direction { North, South, West, East }

fun main() {
    val list = mutableListOf(4, 6)
    val index = list.withIndex()
    println(index.toList())
    list.add(7)
    println(index.toList())
    val set=linkedSetOf("sun","moon")
    val more=set.withIndex()
    set.add("stars")
    println(more.map { it.index to it.value })
    val a = intArrayOf(1,3,4)
    val items = a.withIndex()
    a[1]=21
    println(items.toList())
    println(arrayOf("first", "second").withIndex().toList())
    println(uintArrayOf(1u, 4u).withIndex().toList())
    println("a😀".withIndex().map { it.index to it.value.code })
    for (item in a.withIndex()) println(item.index + item.value)
    for ((i,x) in list.withIndex()) println(i to x)
    val seq = sequenceOf("x","y").withIndex()
    println(seq.map { it.index to it.value }.toList())
    for ((i,v) in seq) println("$i:$v")
    for ((i,v) in sequenceOf(2,3).withIndex()) println(i+v)
    val e=Direction.entries
    val listOfAll=Direction.values().toList()
    println(e==listOfAll)
    println(listOfAll==e)
    println(e === Direction.entries)
    println(e === enumEntries<Direction>())
    println(e.hashCode()==listOfAll.hashCode())
    val other=Direction.values()
    other[1]=Direction.East
    println(e[1])
    println(e.filter { it.ordinal>1 })
    println(e.withIndex().map { it.index to it.value })
}
