@file:Suppress("UNCHECKED_CAST")
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.reflect.*

private fun widen(state: StateFlow<Number>): StateFlow<Any> = state
private fun wider(shared: SharedFlow<Number>): SharedFlow<Any> = shared

fun main() = runBlocking {
    val state = MutableStateFlow(1)
    val view: StateFlow<Number> = state
    println(view === state)
    val any = widen(view)
    println(any === state)
    println(any.value)
    state.value = 2
    println(view.value)
    println(any.value)
    println(any.replayCache)
    println(any.first())
    val erased: Any = any
    println(erased is MutableStateFlow<*>)
    val recovered = erased as MutableStateFlow<Int>
    recovered.value++
    println(view.first())
    println(recovered === state)
    val sealed = state.asStateFlow()
    val sealedAsAny: Any = widen(sealed)
    println(sealedAsAny is MutableStateFlow<*>)
    println(sealedAsAny === sealed)
    println(StateFlow::class.isInstance(state))
    println(StateFlow::class.isInstance(sealed))
    println(MutableStateFlow::class.isInstance(sealed))
    println(StateFlow::class.cast(sealed).value)
    println(SharedFlow::class.cast(sealed).replayCache)
    val shared = MutableSharedFlow<Int>(replay = 1)
    shared.emit(11)
    val widened = wider(shared.asSharedFlow())
    println(widened.first())
    val augmented = widened.onSubscription { emit(12); yield() }
    println(augmented.take(2).toList())
    println(shared.subscriptionCount.value)
    println((augmented as Any) is MutableSharedFlow<*>)
    println((widened as Any as? SharedFlow<Int>)?.first())
    val values = mutableListOf<Int>()
    val source = state.asStateFlow()
    val subscriber = launch(start = CoroutineStart.UNDISPATCHED) {
        (source as Any as StateFlow<*>).take(2).collect { values.add(it as Int) }
    }
    println(state.subscriptionCount.value)
    state.value = 5
    subscriber.join()
    println(values)
    println(state.subscriptionCount.value)
}
