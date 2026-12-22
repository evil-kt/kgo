fun main() {
    val list = mutableListOf(2, 3, 4)
    val iterable: Iterable<Int> = list
    val array = arrayOf(2, 3, 4)
    val map = linkedMapOf("a" to 2, "b" to 3)
    val dest = mutableListOf(0)
    println(list.flatMap { sequenceOf(it, -it) })
    println(iterable.flatMapIndexed { i,v -> sequenceOf(i, v) })
    println(iterable.flatMap { 1..it })
    println(list.flatMapIndexedTo(dest) { i,x -> sequenceOf(i+x) } === dest)
    println(dest)
    println(array.flatMap { 1..it })
    println(array.flatMap { sequenceOf(it * 2) })
    println(array.flatMapIndexed { i,x -> sequenceOf(i, x) })
    println(array.flatMapTo(mutableSetOf()) { sequenceOf(it, it+1) })
    println(map.flatMap { (k, v) -> sequenceOf(k, v.toString()) })
    println(map.flatMap { it.value..4 })
    println(map.flatMapTo(mutableListOf()) { sequenceOf(it.key) })
    var steps = 0
    val lazy = sequenceOf(1,2,3).flatMap { steps++; listOf(it,it+1) }
    println(steps)
    println(lazy.take(3).toList())
    println(steps)
    println(lazy.toList())
    println(sequenceOf(1,2).flatMapIndexed { i,it -> 0..(i+it) }.toList())
    println(sequenceOf(1,2).flatMapIndexedTo(mutableListOf()) { i,v -> sequenceOf(i,v) })
    val same:MutableList<Int> = list.onEach { }.onEachIndexed { _,_ -> }
    println(same===list)
    val values: List<Any> = array.runningReduce<Any,Int> { acc,v -> "$acc:$v" }
    println(values)
    println(list.runningReduceIndexed<Any,Int> { i,acc,v -> "$i($acc,$v)" })
    println(sequenceOf(2,3,4).runningReduce<Any,Int>{ acc,v -> "$acc:$v" }.toList())
    println(array.reduce<Any,Int> { x,y -> "$x,$y" })
    println(array.reduceRightIndexedOrNull<Any,Int> { i,x,y -> "$i($x,$y)" })
    println(list.reduceRight<Any,Int> { x,y -> "$x,$y" })
    println(array.plusElement(5).contentToString())
    println(booleanArrayOf(false, false, true).isSorted())
    println(booleanArrayOf(true, false, true).isSortedDescending())
}
