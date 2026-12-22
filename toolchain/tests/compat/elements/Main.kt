import kotlin.coroutines.*
import kotlinx.coroutines.*

class Trace(val value:String): AbstractCoroutineContextElement(Trace) {
    companion object Key: CoroutineContext.Key<Trace>
}
class Tag(val id:Int): CoroutineContext.Element {
    companion object Key: CoroutineContext.Key<Tag>
    override val key: CoroutineContext.Key<*> get() = Key
}
fun describe(c:CoroutineContext):String = c.fold("") { acc,e ->
    acc + when(e.key) {
        Trace -> "T"
        Tag -> "A"
        CoroutineName -> "N"
        ContinuationInterceptor -> "D"
        else -> "?"
    }
}
fun main() {
    val base:CoroutineContext = Trace("outer") + Tag(7) + CoroutineName("entry")
    println(base[Tag]?.id)
    println(base[Trace]?.value)
    println(base[CoroutineName]?.name)
    println(describe(base))
    val next = base + Trace("new")
    println(describe(next))
    println(next[Trace]?.value)
    println(next.minusKey(Tag)[Tag]?.id)
    println(describe(next.minusKey(Tag)))
    println(describe(base + Dispatchers.Default + Tag(9)))
    runBlocking(base) {
        println(currentCoroutineContext()[Trace]?.value)
        val task = async(Dispatchers.Default + Trace("inner")) {
            val current = currentCoroutineContext()
            current[Trace]!!.value + current[Tag]!!.id
        }
        println(task.await())
        println(currentCoroutineContext()[Trace]?.value)
    }
}
