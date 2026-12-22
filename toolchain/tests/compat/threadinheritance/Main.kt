import kotlin.coroutines.*
import kotlinx.coroutines.*

private abstract class Base : AbstractCoroutineContextElement(Key), ThreadContextElement<Int> {
    companion object Key : CoroutineContext.Key<Base>
    abstract val id: Int
    var saved = 1
    override fun updateThreadContext(context: CoroutineContext): Int {
        val old = saved
        saved = id
        return old
    }
    override fun restoreThreadContext(context: CoroutineContext, oldState: Int) {
        saved = oldState
    }
}

private class Derived : Base() {
    override val id = 17
}

private class Empty : AbstractCoroutineContextElement(Key), ThreadContextElement<Unit> {
    companion object Key : CoroutineContext.Key<Empty>
    var active = false
    override fun updateThreadContext(context: CoroutineContext) {
        check(!active)
        active = true
    }
    override fun restoreThreadContext(context: CoroutineContext, oldState: Unit) {
        check(active)
        active = false
    }
}

private fun inspect(item: CoroutineContext.Element) {
    println(item is ThreadContextElement<*>)
}

fun main() {
    val element: Base = Derived()
    val marker = Empty()
    inspect(element)
    inspect(marker)
    inspect(CoroutineName("plain"))
    runBlocking(element + marker) {
        println(element.saved)
        println(marker.active)
        yield()
        println(currentCoroutineContext()[Base]?.id)
        println(marker.active)
    }
    println(element.saved)
    println(marker.active)
}
