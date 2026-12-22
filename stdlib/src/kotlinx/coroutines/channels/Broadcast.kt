@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY",
    "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "ABSTRACT_MEMBER_NOT_IMPLEMENTED", "DEPRECATION", "NOTHING_TO_INLINE")
@file:OptIn(kotlinx.coroutines.ObsoleteCoroutinesApi::class)

package kotlinx.coroutines.channels

import gokotlin.internal.GoIntrinsic
import kotlin.contracts.*
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.*

/** Compatibility with the channels API in kotlinx.coroutines 1.8.
 * New callers should use SharedFlow for broadcast state and events. */
@ObsoleteCoroutinesApi
@Deprecated("Use SharedFlow or StateFlow for new code")
public interface BroadcastChannel<E> : SendChannel<E> {
    @GoIntrinsic("\$0.OpenSubscription()")
    public fun openSubscription(): ReceiveChannel<E>

    @GoIntrinsic("\$0.Cancel(\$1)", statement = true)
    public fun cancel(cause: CancellationException? = null)
}

@ObsoleteCoroutinesApi
@Deprecated("Use SharedFlow or StateFlow for new code")
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewBroadcastChannel[\$T0](\$0)")
public fun <E> BroadcastChannel(capacity: Int): BroadcastChannel<E>

@ObsoleteCoroutinesApi
@Deprecated("Use StateFlow for new code")
public class ConflatedBroadcastChannel<E> : BroadcastChannel<E> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewBroadcastChannel[\$T0](-1)")
    public constructor()
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ConflatedBroadcast[\$T0](\$0)")
    public constructor(value: E)

    @get:GoIntrinsic("\$0.BroadcastValue()")
    public val value: E
    @get:GoIntrinsic("\$0.BroadcastResult()")
    @PublishedApi internal val current: ChannelResult<E>
    public inline val valueOrNull: E?
        get() {
            val snapshot = current
            return if (snapshot.isSuccess) snapshot.value else null
        }
}

@ObsoleteCoroutinesApi
@Deprecated("Use shareIn for new code")
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Broadcast(\$0,\$1,\$2,\$3,\$4,\$5)")
public fun <E> CoroutineScope.broadcast(
    context: CoroutineContext = EmptyCoroutineContext,
    capacity: Int = 1,
    start: CoroutineStart = CoroutineStart.LAZY,
    onCompletion: CompletionHandler? = null,
    @BuilderInference block: suspend ProducerScope<E>.() -> Unit
): BroadcastChannel<E>

@ObsoleteCoroutinesApi
@Deprecated("Use consumeAsFlow with shareIn for new code")
@OptIn(DelicateCoroutinesApi::class)
public inline fun <E> ReceiveChannel<E>.broadcast(
    capacity: Int = 1, start: CoroutineStart = CoroutineStart.LAZY
): BroadcastChannel<E> {
    val source = this
    val scope = GlobalScope + Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> }
    return scope.broadcast(capacity = capacity, start = start,
        onCompletion = { failure -> source.cancelConsumed(failure) }) {
        for (element in source) send(element)
    }
}

@ObsoleteCoroutinesApi
@Deprecated("Use SharedFlow.collect for new code")
public inline fun <E, R> BroadcastChannel<E>.consume(block: ReceiveChannel<E>.() -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return openSubscription().consume(block)
}

@ObsoleteCoroutinesApi
@Deprecated("Use SharedFlow.collect for new code")
public suspend inline fun <E> BroadcastChannel<E>.consumeEach(action: (E) -> Unit) {
    openSubscription().consumeEach(action)
}

// Internal channel views identify the queue policy, independently of the
// storage used by the platform to hold pending elements.
internal interface BroadcastChannelImpl<E> : BroadcastChannel<E>

internal interface BufferedChannel<E> : Channel<E> {
    @GoIntrinsic("\$0.CheckQueue()", statement = true)
    fun checkSegmentStructureInvariants()
}

internal interface ConflatedBufferedChannel<E> : BufferedChannel<E>
