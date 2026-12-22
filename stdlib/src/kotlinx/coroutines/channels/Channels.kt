// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED", "NOTHING_TO_INLINE")

package kotlinx.coroutines.channels

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

public enum class BufferOverflow { SUSPEND, DROP_OLDEST, DROP_LATEST }

public interface SendChannel<in E> {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnSend(\$0)")
    public val onSend: kotlinx.coroutines.selects.SelectClause2<E, SendChannel<E>>

    @get:GoIntrinsic("\$0.IsClosedForSend()")
    public val isClosedForSend: Boolean

    @GoIntrinsic("\$0.Send(ctx, \$1)")
    public suspend fun send(element: E)
    @GoIntrinsic("\$0.TrySend(\$1)")
    public fun trySend(element: E): ChannelResult<Unit>
    @GoIntrinsic("\$0.Close(\$1)")
    public fun close(cause: Throwable? = null): Boolean
    @GoIntrinsic("\$0.InvokeOnClose(\$1)")
    public fun invokeOnClose(handler: (cause: Throwable?) -> Unit)
}

public interface ReceiveChannel<out E> {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnReceiveCatching(\$0)")
    public val onReceiveCatching: kotlinx.coroutines.selects.SelectClause1<ChannelResult<E>>

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnReceive(\$0)")
    public val onReceive: kotlinx.coroutines.selects.SelectClause1<E>

    @get:GoIntrinsic("\$0.IsClosedForReceive()")
    public val isClosedForReceive: Boolean
    @get:GoIntrinsic("\$0.IsEmpty()")
    public val isEmpty: Boolean
    @GoIntrinsic("\$0.Receive(ctx)")
    public suspend fun receive(): E
    @GoIntrinsic("\$0.ReceiveCatching(ctx)")
    public suspend fun receiveCatching(): ChannelResult<E>
    @GoIntrinsic("\$0.TryReceive()")
    public fun tryReceive(): ChannelResult<E>
    @GoIntrinsic("\$0.Iterator()")
    public operator fun iterator(): ChannelIterator<E>
    @GoIntrinsic("\$0.Cancel(\$1)")
    public fun cancel(cause: CancellationException? = null)

    @Deprecated("Binary compatibility with earlier channel implementations", level = DeprecationLevel.HIDDEN)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CancelChannelWithFailure(\$0,\$1)")
    public fun cancel(cause: Throwable? = null): Boolean
}

public interface ChannelIterator<out E> {
    @GoIntrinsic("\$0.HasNext(ctx)")
    public suspend operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public operator fun next(): E
}

/** Buffered and rendezvous operations share a queue of resumable continuations. */
public interface Channel<E> : SendChannel<E>, ReceiveChannel<E> {
    public companion object {
        public const val RENDEZVOUS: Int = 0
        public const val DEFAULT_BUFFER_PROPERTY_NAME: String = "kotlinx.coroutines.channels.defaultBuffer"
        public const val BUFFERED: Int = -2
        public const val UNLIMITED: Int = Int.MAX_VALUE
        public const val CONFLATED: Int = -1
    }
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCoroutineChannel[\$T0](\$0,\$1,\$2)")
public fun <E> Channel(
    capacity: Int = Channel.RENDEZVOUS,
    onBufferOverflow: BufferOverflow = BufferOverflow.SUSPEND,
    onUndeliveredElement: ((E) -> Unit)? = null
): Channel<E>

public class ChannelResult<out E> private constructor() {
    public companion object {
        @kotlinx.coroutines.InternalCoroutinesApi
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ChannelSuccess[\$T0](\$0)")
        public fun <E> success(value: E): ChannelResult<E>
        @kotlinx.coroutines.InternalCoroutinesApi
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ChannelFailure[\$T0]()")
        public fun <E> failure(): ChannelResult<E>
        @kotlinx.coroutines.InternalCoroutinesApi
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ChannelClosed[\$T0](\$0)")
        public fun <E> closed(cause: Throwable?): ChannelResult<E>
    }

    @get:GoIntrinsic("!\$0.IsFailure()")
    public val isSuccess: Boolean
    @get:GoIntrinsic("\$0.IsFailure()")
    public val isFailure: Boolean
    @get:GoIntrinsic("\$0.IsClosed()")
    public val isClosed: Boolean
    @get:GoIntrinsic("\$0.Value()")
    @PublishedApi internal val value: E
    @GoIntrinsic("\$0.ExceptionOrNull()")
    public fun exceptionOrNull(): Throwable?
    public inline fun getOrNull(): E? = if (isSuccess) value else null
    @PublishedApi
    @GoIntrinsic("\$0.GetOrThrowForApi(\$1)")
    internal fun getOrThrowForApi(legacy: Boolean): E
    public inline fun getOrThrow(): E = getOrThrowForApi(kotlinx.coroutines.legacyCoroutineApi())
    @GoIntrinsic("\$0.String()")
    public override fun toString(): String
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other: Any?): Boolean
    @GoIntrinsic("\$0.HashCode()")
    public override fun hashCode(): Int
}
public inline fun <E> ChannelResult<E>.getOrElse(onFailure: (Throwable?) -> E): E {
    contract { callsInPlace(onFailure, InvocationKind.AT_MOST_ONCE) }
    return if (isSuccess) value else onFailure(exceptionOrNull())
}
public inline fun <E> ChannelResult<E>.onSuccess(action: (E) -> Unit): ChannelResult<E> {
    contract { callsInPlace(action, InvocationKind.AT_MOST_ONCE) }
    if (isSuccess) action(value)
    return this
}
public inline fun <E> ChannelResult<E>.onFailure(action: (Throwable?) -> Unit): ChannelResult<E> {
    contract { callsInPlace(action, InvocationKind.AT_MOST_ONCE) }
    if (isFailure) action(exceptionOrNull())
    return this
}
public inline fun <E> ChannelResult<E>.onClosed(action: (Throwable?) -> Unit): ChannelResult<E> {
    contract { callsInPlace(action, InvocationKind.AT_MOST_ONCE) }
    if (isClosed) action(exceptionOrNull())
    return this
}

public class ClosedReceiveChannelException : NoSuchElementException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewClosedReceiveChannelException(\$0)")
    public constructor(message: String?) : super(message)
}
public class ClosedSendChannelException : IllegalStateException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewClosedSendChannelException(\$0)")
    public constructor(message: String?) : super(message)
}

public interface ProducerScope<in E> : CoroutineScope, SendChannel<E> {
    @get:GoIntrinsic("\$0.CoroutineChannel")
    public val channel: SendChannel<E>
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProduceChannel(\$0,\$1,\$2,\$3)")
public fun <E> CoroutineScope.produce(
    context: CoroutineContext = EmptyCoroutineContext,
    capacity: Int = 0,
    @BuilderInference block: suspend ProducerScope<E>.() -> Unit
): ReceiveChannel<E>

@kotlinx.coroutines.InternalCoroutinesApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProduceWithCompletion(\$0,\$1,\$2,\$3,\$4,\$5)")
public fun <E> CoroutineScope.produce(
    context: CoroutineContext = EmptyCoroutineContext,
    capacity: Int = 0,
    start: kotlinx.coroutines.CoroutineStart = kotlinx.coroutines.CoroutineStart.DEFAULT,
    onCompletion: kotlinx.coroutines.CompletionHandler? = null,
    @BuilderInference block: suspend ProducerScope<E>.() -> Unit
): ReceiveChannel<E>

/** Compatibility with the original positional capacity overload. */
public inline fun <E> CoroutineScope.produce(bufferSize: Int, noinline block: suspend ProducerScope<E>.() -> Unit): ReceiveChannel<E> =
    produce(EmptyCoroutineContext, bufferSize, block)

@PublishedApi
internal inline fun ReceiveChannel<*>.cancelConsumed(cause: Throwable?) {
    cancel(when (cause) {
        null -> null
        is CancellationException -> cause
        else -> CancellationException("Channel was consumed, consumer had failed", cause)
    })
}

public inline fun <E,R> ReceiveChannel<E>.consume(block: ReceiveChannel<E>.() -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    var failure: Throwable? = null
    try { return block() }
    catch (cause: Throwable) {
        failure = cause
        throw cause
    } finally { cancelConsumed(failure) }
}
public suspend inline fun <E> ReceiveChannel<E>.consumeEach(action: (E) -> Unit) {
    consume { for (element in this) action(element) }
}
public suspend inline fun <E> ReceiveChannel<E>.toList(): List<E> {
    val result = mutableListOf<E>()
    consumeEach { result.add(it) }
    return result
}

/** Go conversion is explicit. Non-representable buffer policies are rejected. */
@GoIntrinsic("\$0.AsGo()")
public fun <E> Channel<E>.asGo(): Chan<E>
@GoIntrinsic("\$0.AsGoReceive()")
public fun <E> ReceiveChannel<E>.asGo(): RecvChan<E>
@GoIntrinsic("\$0.AsGoSend()")
public fun <E> SendChannel<E>.asGo(): SendChan<E>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FromGoChannel(\$0)")
public fun <E> Chan<E>.asChannel(): Channel<E>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FromGoReceive(\$0)")
public fun <E> RecvChan<E>.asChannel(): ReceiveChannel<E>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FromGoSend(\$0)")
public fun <E> SendChan<E>.asChannel(): SendChannel<E>

@GoIntrinsic("\$0.AwaitClose(ctx,\$1)")
public suspend fun ProducerScope<*>.awaitClose(block: () -> Unit = {})
