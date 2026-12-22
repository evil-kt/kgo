import kotlin.reflect.KProperty
import kotlinx.coroutines.*

private class State {
    companion object {
        var reads = 0
        val value by lazy {
            reads++
            listOf(2, 3, 5)
        }
    }
}

private class Recorder(private var value: Int) {
    operator fun getValue(receiver: Any?, property: KProperty<*>): Int {
        println("get " + property.name)
        return value
    }
    operator fun setValue(receiver: Any?, property: KProperty<*>, next: Int) {
        println("set " + property.name)
        value = next
    }
}

fun main() {
    println(State.reads)
    println(State.value)
    println(State.value === State.value)
    println(State.reads)
    var calls = 0
    val lazyValue by lazy { ++calls }
    println(calls)
    println(lazyValue)
    println(lazyValue)
    var counter by Recorder(4)
    val update: () -> Unit = { counter += 3 }
    update()
    println(counter)
    runBlocking {
        val fields = mutableMapOf("value" to 5)
        var value by fields
        launch { yield(); value += 9 }.join()
        println(value)
        println(fields["value"])
    }
}
