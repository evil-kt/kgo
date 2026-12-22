@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*

private data class Row(val value: Int)
private val parity: (Int) -> Int = { it % 2 }

fun main() = runBlocking {
    val state: Flow<Int> = MutableStateFlow(7)
    println(state === state.distinctUntilChanged())
    println(state === state.cancellable())
    println(state === state.conflate())
    println(state === state.flowOn(Dispatchers.Default))
    val distinct = flowOf(1, 3, 2, 4, 5).distinctUntilChangedBy(parity)
    println(distinct === distinct.distinctUntilChangedBy(parity))
    println(distinct.toList())
    println(flowOf(Row(1), Row(1), Row(2)).distinctUntilChangedBy(Row::value).toList())
    val source = listOf(1, 2).asFlow()
    println(source === source.cancellable())
    val checked = flow { emit(42) }
    println(checked === checked.cancellable())

    val channel = Channel<Int>(1)
    val once = channel.consumeAsFlow()
    println(once.produceIn(this) === channel)
    try { once.produceIn(this) } catch (e: IllegalStateException) { println("claimed") }
    println(channel.receiveAsFlow().produceIn(this) === channel)
    channel.cancel()

    val steps = mutableListOf<Int>()
    var sent = 0
    flow { repeat(8) { sent++; emit(it) } }.buffer(1).buffer(2).collect {
        steps.add(sent)
    }
    println(steps)
    val values = flow {
        emit(currentCoroutineContext()[CoroutineName]?.name)
        yield()
        emit(currentCoroutineContext()[CoroutineName]?.name)
    }.flowOn(CoroutineName("upstream")).flowOn(CoroutineName("nearby"))
    withContext(CoroutineName("downstream")) {
        values.collect { println(it + " -> " + currentCoroutineContext()[CoroutineName]?.name) }
    }
    val hot = MutableSharedFlow<Int>()
    val results = mutableListOf<String>()
    val listeners = List(5) { id ->
        launch(start = CoroutineStart.UNDISPATCHED) {
            hot.take(2).collect { results.add("$id=$it") }
        }
    }
    hot.emit(10)
    hot.emit(20)
    listeners.joinAll()
    println(results)
}
