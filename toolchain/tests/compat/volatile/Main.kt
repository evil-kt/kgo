import kotlin.concurrent.Volatile
import kotlinx.coroutines.*

@Volatile private var published = false
private var payload = 0

class Signal {
    @Volatile var value: String? = null
    @Volatile private var stop = false
    @Volatile lateinit var text: String
    fun close() { stop = true }
    fun open():Boolean = !stop
    fun ready():Boolean = ::text.isInitialized
}

fun main()=runBlocking {
    val signal=Signal()
    val reader=async(Dispatchers.Default){
        withTimeout(5000L){
            while(signal.open() || !published) yield()
            println(signal.ready())
            println(signal.text)
            println(signal.value)
            payload
        }
    }
    val writer=launch(Dispatchers.Default){
        payload=42
        signal.text="ready"
        signal.value="done"
        signal.close()
        published=true
    }
    println(reader.await())
    writer.join()
}
