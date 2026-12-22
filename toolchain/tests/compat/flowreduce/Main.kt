@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun main() = runBlocking {
    val a = flowOf(1,2,3,4)
    println(a.runningReduce { x,y -> yield(); x+y }.toList())
    println(a.reduce { x,y -> delay(1); x*y })
    val b = flowOf<Int?>(null,2,3,null)
    println(b.last())
    println(b.lastOrNull())
    println(b.runningReduce { x,y -> (x ?: 0) + (y ?: 0) }.toList())
    println(b.reduce { x,y -> (x ?: 0) + (y ?: 0) })
    println(a.last())
    println(a.lastOrNull())
    println(emptyFlow<String>().lastOrNull())
    try { emptyFlow<Int>().last() } catch (e:NoSuchElementException) {println("empty last")}
    try { emptyFlow<Int>().reduce { x,y -> x+y } } catch (e:NoSuchElementException) {println("empty reduce")}
    val dest = mutableListOf(0)
    println(a.toCollection(dest) === dest)
    println(dest)
    println(a.transformLatest<Int,Int> { if (it<4) awaitCancellation(); emit(it); yield(); emit(-it) }.toList())
}
