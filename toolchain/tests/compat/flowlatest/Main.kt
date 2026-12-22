import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val stream = flowOf(1,2,3)
    stream.collectLatest { v ->
        try {
            if(v!=3) awaitCancellation()
            println("latest $v")
        } finally { println("end $v") }
    }
    println(stream.mapLatest { v -> if(v<3) awaitCancellation(); v*2 }.toList())
    println(stream.flatMapLatest { v -> if(v<3) awaitCancellation(); flowOf(v,v+10) }.toList())
    val a = (1..3).asFlow()
    val b = (4..6).asFlow()
    println(merge(a,b).toList().sorted())
    println(stream.flatMapMerge(2) { v -> flow { yield(); emit(v); emit(v*v) } }.toList().sorted())
    println(coroutineContext.job.children.count())
}
