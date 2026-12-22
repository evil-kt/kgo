import kotlin.coroutines.*
import kotlinx.coroutines.*

private class Box {
    var current: String? = null
    val events = mutableListOf<String>()
}

private class Tenant(private val box: Box, val name: String) :
    ThreadContextElement<String?>, AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<Tenant>

    override fun updateThreadContext(context: CoroutineContext): String? {
        val old = box.current
        box.current = name
        box.events.add("+" + name)
        return old
    }
    override fun restoreThreadContext(context: CoroutineContext, oldState: String?) {
        box.events.add("-" + name)
        box.current = oldState
    }
}

private class Marker(private val box: Box) :
    ThreadContextElement<Int>, AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<Marker>
    override fun updateThreadContext(context: CoroutineContext): Int {
        box.events.add("+mark")
        return 71
    }
    override fun restoreThreadContext(context: CoroutineContext, oldState: Int) {
        check(oldState == 71)
        box.events.add("-mark")
    }
}

private suspend fun observe(box: Box, expected: String) {
    check(currentCoroutineContext()[Tenant]?.name == expected)
    check(box.current == expected)
    println(box.current)
}

private suspend fun nested(box: Box) {
    observe(box, "outer")
    withContext(Tenant(box, "inner")) {
        observe(box, "inner")
        yield()
        observe(box, "inner")
    }
    observe(box, "outer")
}

fun main() {
    val box = Box()
    val first = Tenant(box, "outer")
    runBlocking(first + Marker(box)) {
        observe(box, "outer")
        yield()
        observe(box, "outer")
    }
    println(box.current)
    println(box.events)
    box.events.clear()
    runBlocking(first) {
        nested(box)
        try {
            withContext(Tenant(box, "failing")) {
                yield()
                observe(box, "failing")
                error("stopped")
            }
        } catch (e: IllegalStateException) {
            println(e.message)
        }
        observe(box, "outer")
        val child = launch(Tenant(box, "child"), start = CoroutineStart.UNDISPATCHED) {
            try {
                observe(box, "child")
                awaitCancellation()
            } finally {
                println("cleanup " + box.current)
            }
        }
        observe(box, "outer")
        child.cancelAndJoin()
        observe(box, "outer")
    }
    println(box.current)
    val element: ThreadContextElement<String?> = first
    val prior = element.updateThreadContext(first)
    println(box.current)
    element.restoreThreadContext(first, prior)
    println(box.current)
}
