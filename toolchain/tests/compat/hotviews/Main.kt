import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private fun inspect(x: Any) {
    println(x is Flow<*>)
    println(x is FlowCollector<*>)
    println(x is SharedFlow<*>)
    println(x is MutableSharedFlow<*>)
    println(x is StateFlow<*>)
    println(x is MutableStateFlow<*>)
    println((x as? SharedFlow<*>)?.replayCache)
    println((x as? StateFlow<*>)?.value)
}

fun main() = runBlocking {
    val mutable = MutableStateFlow(1)
    val read = mutable.asStateFlow()
    val again = mutable.asStateFlow()
    println(mutable === read)
    println(read === again)
    inspect(mutable)
    inspect(read)
    mutable.value = 4
    println(read.first())
    println(read.value)
    println(read.replayCache)
    val shared = mutable.asSharedFlow()
    println(shared === mutable)
    inspect(shared)
    println(shared.first())
    inspect(read.onSubscription { emit(2) })
    println(read.onSubscription { emit(2) }.take(2).toList())
    val bus = MutableSharedFlow<String>(replay = 1)
    bus.emit("A")
    inspect(bus)
    inspect(bus.asSharedFlow())
    println(bus.asSharedFlow().first())
    val state = flowOf(3, 4).stateIn(this)
    println(state is MutableStateFlow<*>)
    println(state.value)
    val published = flowOf("ok").shareIn(this, SharingStarted.Eagerly, 1)
    println(published.first())
    println(published is MutableSharedFlow<*>)
}
