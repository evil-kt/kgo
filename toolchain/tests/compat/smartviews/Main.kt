import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private suspend fun read(initial: Boolean) = coroutineScope {
    val value: StateFlow<String?>
    if (initial) {
        value = MutableStateFlow(null)
        println(value.value)
    } else {
        value = flowOf("two").stateIn(this)
        println("value " + value.value)
        println(value.value.length)
    }
    println(value.value?.length)
    val number: Deferred<Int?>
    if (initial) {
        number = async<Int?> { null }
    } else {
        number = async { yield(); 42 }
        println(number.await() + 1)
    }
    println(number.await())
}

fun main() = runBlocking {
    read(false)
    read(true)
}
