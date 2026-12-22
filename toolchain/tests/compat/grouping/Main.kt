fun main() {
    val words = mutableListOf("a", "tree", "to", "tea", "be")
    var calls = 0
    val groups = words.groupingBy { calls++; it.first() }
    println(calls)
    println(groups.eachCount())
    println(calls)
    words.add("bee")
    println(groups.fold(0) { size, s -> size + s.length })
    println(groups.fold({ k,_ -> k.toString() }, { _, a, b -> a + b }))
    println(groups.reduce { _, a, b -> a + "-" + b })
    val initial = mutableMapOf('a' to 4)
    println(groups.eachCountTo(initial))
    println(initial)
    println(arrayOf("abc","xyz","z").groupingBy { it.length }.eachCount())
    println(sequenceOf(2,3,5,7,11).groupingBy { it % 3 }.eachCount())
    println("a😀a".groupingBy { it.code }.eachCount())
    val totals: Map<Char,Int> = groups.aggregate { _, count: Int?, s, first ->
        if (first) s.length else count!! + s.length
    }
    println(totals)
}
