fun main() {
    val s = sequenceOf(2,3,5,7,11)
    println(s.runningFold(1){a,b->a+b}.toList())
    println(s.scanIndexed(0){i,a,b->i+a+b}.take(3).toList())
    println(s.runningReduce{a,b->a*b}.toList())
    println(s.zipWithNext{a,b->b-a}.toList())
    println(s.windowed(3,2,true).toList())
    println(s.windowed(2,3,true).toList())
    println(s.distinctBy{it%3}.toList())
    println(s.filterIndexed{i,x -> i+x>4}.toList())
    println((s + 19 - 5).toList())
    println(s.sortedByDescending { it }.take(3).toList())
    val once=s.constrainOnce()
    println(once.first())
    try { println(once.first()) } catch(e:IllegalStateException){println("once")}
    println(emptySequence<Int>().ifEmpty { s }.take(2).toList())
}
