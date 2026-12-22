@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class)

import kotlin.coroutines.*
import kotlinx.coroutines.*

private class Trace(val name: String) : AbstractCoroutineContextElement(Key), CopyableThreadContextElement<String> {
    companion object Key : CoroutineContext.Key<Trace>
    var childCount = 0

    override fun updateThreadContext(context: CoroutineContext): String = name
    override fun restoreThreadContext(context: CoroutineContext, oldState: String) {
        check(oldState == name)
    }
    override fun copyForChild(): Trace {
        childCount++
        return Trace(name + "." + childCount)
    }
    override fun mergeForChild(overwritingElement: CoroutineContext.Element): CoroutineContext {
        val other = overwritingElement as Trace
        return Trace(name + "/" + other.name)
    }
}

private suspend fun trace(): String = currentCoroutineContext()[Trace]!!.name

fun main() {
    val root = Trace("top")
    runBlocking(root) {
        val inherited = currentCoroutineContext()[Trace]!!
        println(trace())
        val one = async(start = CoroutineStart.LAZY) {
            println(trace())
            coroutineScope { println(trace()) }
            val nested = async { trace() }
            nested.await()
        }
        val two = async { trace() }
        println(two.await())
        println(one.await())
        val replaced = async(Trace("explicit")) { trace() }
        println(replaced.await())
        println(withContext(Trace("region")) { trace() })
        println(withContext(CoroutineName("tag")) { trace() })
        println(trace())
        println(inherited.childCount)
    }
    println(root.childCount)
    runBlocking {
        println(withContext(Trace("local")) { trace() })
        println(async(Trace("child")) { trace() }.await())
    }
}
