@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlinx.coroutines.flow

import gokotlin.internal.GoIntrinsic
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*

@FlowPreview
public const val DEFAULT_CONCURRENCY_PROPERTY_NAME: String = "kotlinx.coroutines.flow.defaultConcurrency"
@FlowPreview
public const val DEFAULT_CONCURRENCY: Int = 16

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowOnRef(\$0,\$1)")
public fun <T> Flow<T>.flowOn(context: CoroutineContext): Flow<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.BufferRef(\$0,\$1,\$2)")
public fun <T> Flow<T>.buffer(capacity:Int = Channel.BUFFERED, onBufferOverflow:BufferOverflow = BufferOverflow.SUSPEND): Flow<T>
public inline fun <T> Flow<T>.conflate():Flow<T> = buffer(Channel.CONFLATED)

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ChannelFlowRef(\$0)")
public fun <T> channelFlow(@BuilderInference block:suspend ProducerScope<T>.()->Unit): Flow<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CallbackFlowRef(\$0)")
public fun <T> callbackFlow(@BuilderInference block:suspend ProducerScope<T>.()->Unit): Flow<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ChannelAsFlow(\$0,true)")
public fun <T> ReceiveChannel<T>.consumeAsFlow(): Flow<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProduceInRef(\$0,\$1)")
public fun <T> Flow<T>.produceIn(scope:CoroutineScope): ReceiveChannel<T>

public suspend inline fun <T> Flow<T>.collectLatest(crossinline action:suspend (T)->Unit) {
    coroutineScope {
        var previous:Job? = null
        this@collectLatest.collect { value ->
            previous?.cancelAndJoin()
            previous = launch(start = CoroutineStart.UNDISPATCHED) { action(value) }
        }
    }
}
public inline fun <T,R> Flow<T>.mapLatest(crossinline transform:suspend (T)->R): Flow<R> =
    channelFlow { this@mapLatest.collectLatest { send(transform(it)) } }
public inline fun <T,R> Flow<T>.flatMapLatest(crossinline transform:suspend (T)->Flow<R>): Flow<R> =
    channelFlow { this@flatMapLatest.collectLatest { item -> transform(item).collect { send(it) } } }
public inline fun <T,R> Flow<T>.flatMapMerge(concurrency: Int = DEFAULT_CONCURRENCY, crossinline transform:suspend (T)->Flow<R>):Flow<R> {
    require(concurrency>0)
    if (concurrency == 1) return flatMapConcat(transform)
    return channelFlow {
        val permits = kotlinx.coroutines.sync.Semaphore(concurrency)
        this@flatMapMerge.collect { v ->
            val inner=transform(v)
            permits.acquire()
            launch {
                try { inner.collect { send(it) } } finally { permits.release() }
            }
        }
    }
}
public inline fun <T> Flow<Flow<T>>.flattenMerge(concurrency:Int=DEFAULT_CONCURRENCY):Flow<T> = flatMapMerge(concurrency) { it }
public inline fun <T> merge(vararg flows:Flow<T>):Flow<T> = channelFlow {
    for (source in flows) launch { source.collect { send(it) } }
}
public inline fun <T> Iterable<Flow<T>>.merge():Flow<T> = channelFlow {
    for (source in this@merge) launch { source.collect { send(it) } }
}

public inline fun <T, R> Flow<T>.transformLatest(
    @BuilderInference crossinline transform: suspend FlowCollector<R>.(value: T) -> Unit
): Flow<R> = channelFlow {
    this@transformLatest.collectLatest { value ->
        flow<R> { transform(value) }.collect { send(it) }
    }
}
