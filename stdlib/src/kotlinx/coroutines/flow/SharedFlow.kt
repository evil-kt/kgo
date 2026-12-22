@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlinx.coroutines.flow

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlinx.coroutines.channels.BufferOverflow

@GoRuntime("HotFlow")
public interface SharedFlow<out T> : Flow<T> {
    @get:GoIntrinsic("\$0.ReplayCache()")
    public val replayCache: List<T>

    // Collection can end only by cancellation or failure.
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectRef(ctx,\$0,\$1)")
    override suspend fun collect(collector: FlowCollector<T>): Nothing
}

/** A shared stream keeps writing to the supplied destination until the collector is cancelled. */
public suspend inline fun <T> SharedFlow<T>.toList(destination: MutableList<T>): Nothing =
    collect(FlowCollector { value -> destination.add(value) })

public suspend inline fun <T> SharedFlow<T>.toSet(destination: MutableSet<T>): Nothing =
    collect(FlowCollector { value -> destination.add(value) })

@GoRuntime("HotFlow")
public interface StateFlow<out T> : SharedFlow<T> {
    @get:GoIntrinsic("\$0.Value()")
    public val value: T
}

@GoRuntime("HotFlow")
public interface MutableSharedFlow<T> : SharedFlow<T>, FlowCollector<T> {
    @GoIntrinsic("\$0.Emit(ctx, \$1)")
    override suspend fun emit(value: T)
    @GoIntrinsic("\$0.TryEmit(\$1)")
    public fun tryEmit(value: T): Boolean
    @get:GoIntrinsic("\$0.SubscriptionCount()")
    public val subscriptionCount: StateFlow<Int>
    @GoIntrinsic("\$0.ResetReplayCache()")
    public fun resetReplayCache()
}

@GoRuntime("HotFlow")
public interface MutableStateFlow<T> : StateFlow<T>, MutableSharedFlow<T> {
    @get:GoIntrinsic("\$0.Value()")
    @set:GoIntrinsic("\$0.SetValue(\$1)", statement = true)
    override var value: T
    @GoIntrinsic("\$0.CompareAndSet(\$1,\$2)")
    public fun compareAndSet(expect: T, update: T): Boolean
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewSharedFlow[\$T0](\$0,\$1,\$2)")
public fun <T> MutableSharedFlow(
    replay: Int = 0,
    extraBufferCapacity: Int = 0,
    onBufferOverflow: BufferOverflow = BufferOverflow.SUSPEND
): MutableSharedFlow<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewStateFlow[\$T0](\$0)")
public fun <T> MutableStateFlow(value: T): MutableStateFlow<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReadOnlyHotFlow(\$0,true)")
public fun <T> MutableStateFlow<T>.asStateFlow(): StateFlow<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReadOnlyHotFlow(\$0,false)")
public fun <T> MutableSharedFlow<T>.asSharedFlow(): SharedFlow<T>
public inline fun <T> MutableStateFlow<T>.update(function: (T) -> T) {
    while (true) {
        val previous = value
        if (compareAndSet(previous, function(previous))) return
    }
}
public inline fun <T> MutableStateFlow<T>.updateAndGet(function: (T) -> T): T {
    while (true) {
        val previous = value
        val next = function(previous)
        if (compareAndSet(previous, next)) return next
    }
}
public inline fun <T> MutableStateFlow<T>.getAndUpdate(function: (T) -> T): T {
    while (true) {
        val previous = value
        if (compareAndSet(previous, function(previous))) return previous
    }
}


/** Register before invoking the action so values emitted during the
 * action belong to this subscriber, including for a zero-replay source. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnSubscriptionRef[\$T0](\$0, \$1)")
public fun <T> SharedFlow<T>.onSubscription(action: suspend FlowCollector<T>.() -> Unit): SharedFlow<T>
