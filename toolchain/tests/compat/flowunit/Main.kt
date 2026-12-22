import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    var reductions = 0
    flowOf(Unit, Unit, Unit).reduce { _, _ -> yield(); reductions++; Unit }
    println(reductions)
    println(flowOf(Unit, Unit, Unit).runningReduce { _, _ -> yield(); reductions++; Unit }.count())
    println(reductions)
}
