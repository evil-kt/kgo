import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val values = flowOf(1,1,2,2,3,4,5)
    println(values.distinctUntilChanged().dropWhile { it<2 }.takeWhile { it < 4 }.toList())
    println((1..6).asFlow().mapNotNull { if(it%2==0) it else null }.toList())
    println(intArrayOf(3,5,1).asFlow().flatMapConcat { flowOf(it,it*2) }.toList())
    println(sequenceOf(1,2,3).asFlow().scan(0) { a,b -> yield(); a+b }.toList())
    println(values.fold(0){a,b -> a+b})
    println(values.singleOrNull())
    println(values.first { it>2 })
    println(emptyFlow<Int>().firstOrNull())
    println(emptyFlow<Int>().onEmpty { emit(42) }.single())
    println(values.distinctUntilChangedBy { it%2 }.count())
    println(values.toSet())
    println(values.onStart { emit(0) }.onCompletion { emit(99) }.toList())
    var loops = 0
    val stopped = flow<Int> {
        try {
            while(true){yield();emit(++loops)}
        } finally {println("unwind")}
    }
    println(stopped.takeWhile { it<4 }.toList())
    println(loops)
    println(flowOf(1,2,3).transformWhile<Int,String> { emit("v$it"); it<2 }.toList())
}
