fun main(){
    val data=mutableListOf("one","two")
    var reads=0
    val view=Iterable { reads++;data.iterator() }
    println(view.withIndex().map { it.index.toString()+it.value })
    data.add("three")
    println(view.toList())
    println(reads)
    val items=data.iterator().withIndex()
    items.forEach { println(it) }
    val row=IndexedValue(3,"value")
    println(row.index)
    println(row.value)
    val numbers:Collection<Int> = setOf(3,1,4)
    println(numbers.toTypedArray().toList())
    println(numbers.containsAll(setOf(1,4)))
    println(numbers.toMutableList())
    val maybe:Iterable<Int?> = listOf(1,null,3)
    println(maybe.filterNotNullTo(mutableSetOf()))
    try {println(maybe.requireNoNulls())}catch(e:IllegalArgumentException){println("contains null")}
    println(listOf(1,2,3).slice(listOf(2,0)))
    println(sequenceOf(2 to 3,4 to 5).unzip())
    val pairs:Iterable<Pair<Int,String>> = listOf(1 to "abc", 2 to "def")
    println(pairs.unzip())
    println(sequenceOf(1,null,2).filterNotNullTo(mutableListOf()))
}
