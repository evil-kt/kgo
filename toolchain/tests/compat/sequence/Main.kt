import kotlinx.coroutines.*
fun main(){
    var effects=0
    val infinite = sequence {
        var i=0
        while (true) {
            effects++
            yield(i++)
        }
    }
    println(effects)
    println(infinite.take(3).toList())
    println(effects)
    println(infinite.first())
    println(effects)
    val nested = sequence {
        yield(1)
        yieldAll(listOf(2,3))
        yieldAll(sequenceOf(4,5))
        yield(6)
    }
    println(nested.toList())
    val it = iterator { yield(42); yield(7) }
    println(it.hasNext())
    println(it.hasNext())
    println(it.next())
    println(it.next())
    println(it.hasNext())
    runBlocking {
        var sum=0
        for (x in infinite) {
            yield()
            sum+=x
            if (x==4) break
        }
        println(sum)
        println(effects)
    }
}
