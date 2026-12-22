@file:OptIn(ExperimentalStdlibApi::class)
@file:Suppress("DEPRECATION")
import kotlin.coroutines.*
import kotlinx.coroutines.*

class Event(val visible:Boolean):AbstractCoroutineContextElement(Event) {
    companion object Key : CoroutineContext.Key<Event>
}
class Visible {
    companion object Key : AbstractCoroutineContextKey<Event,Event>(
        Event, { item -> if (item is Event && item.visible) item else null }
    )
}
fun main() {
    val visible = Event(true)
    val hidden = Event(false)
    println(visible.getPolymorphicElement(Visible) === visible)
    println(hidden.getPolymorphicElement(Visible) == null)
    println(visible.minusPolymorphicKey(Visible) === EmptyCoroutineContext)
    println(hidden.minusPolymorphicKey(Visible) === hidden)
    println(visible[Visible] == null)
    println(visible.getPolymorphicElement(Event) === visible)
    val d: CoroutineContext = Dispatchers.Default + CoroutineName("test")
    println(d[CoroutineDispatcher] === Dispatchers.Default)
    println(d.minusKey(CoroutineDispatcher)[ContinuationInterceptor] == null)
    println(d.minusKey(CoroutineDispatcher)[CoroutineName]?.name)
    runBlocking {
        val c = currentCoroutineContext()
        println(c[ContinuationInterceptor] != null)
        println(c[CoroutineDispatcher] === c[ContinuationInterceptor])
        println(c === coroutineContext)
        withContext(Dispatchers.IO) {
            println(currentCoroutineContext()[CoroutineDispatcher] === Dispatchers.IO)
        }
    }
}
