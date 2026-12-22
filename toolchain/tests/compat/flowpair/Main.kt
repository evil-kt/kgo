import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main()=runBlocking {
    val a = flowOf(1,2,3)
    val b = flowOf("a","b")
    println(a.zip(b) { n,t -> yield(); "$n$t" }.toList())
    println(b.zip(a) { t,n -> "$t$n" }.toList())
    println(a.combine(b) { n,t -> "$n$t" }.toList())
    println(combine(flowOf("prefix"), a) { t,n -> "$t$n" }.toList())
    println(combine(flowOf(2),flowOf(3),flowOf(4)) { x,y,z -> x*y*z }.single())
    println(combineTransform(flowOf(1),flowOf(2)) { x,y -> emit(x+y);emit(x-y) }.toList())
    println(emptyFlow<Int>().zip(a) { n,m -> n+m }.toList())
    println(a.zip(emptyFlow<Int>()) { n,m -> n+m }.toList())
    val waits = flow<Int> { awaitCancellation() }
    println(withTimeout(2000L) { waits.zip(emptyFlow<Int>()){ x,y->x+y }.toList() })
    println(coroutineContext.job.children.count())
    try {
        a.zip(flow<Int>{yield();throw IllegalArgumentException("stop")}) { x,y->x+y }.collect()
    } catch(e:IllegalArgumentException) {println(e.message)}
}
