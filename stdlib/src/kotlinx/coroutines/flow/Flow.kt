// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlinx.coroutines.flow

import kotlinx.coroutines.ExperimentalCoroutinesApi

import gokotlin.internal.GoIntrinsic
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// A collector is an object with a suspending emit method. The native
// operator takes a callback at the invocation boundary. The object stays
// observable across ordinary Kotlin calls and projections.

/** An asynchronous stream of values. A cold flow starts when collected. */
public interface Flow<out T> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectRef(ctx,\$0,\$1)")
    public suspend fun collect(collector: FlowCollector<T>)
}

/** Base class for flows that preserve the caller context and exception transparency. */
@ExperimentalCoroutinesApi
public abstract class AbstractFlow<T> : Flow<T> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectRef(ctx,\$0,\$1)")
    final override suspend fun collect(collector: FlowCollector<T>)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectSafelyRef(ctx,\$0,\$1)")
    public abstract suspend fun collectSafely(collector: FlowCollector<T>)
}

/** The `this` of the block of [flow]: the `emit` function of the collector. */
public fun interface FlowCollector<in T> {
    /** Hands [value] to the collector and waits until it has dealt with it. An exception of the collector comes out of this call, in the flow's body. */
    @GoIntrinsic("\$0.Emit(ctx,\$1)")
    public suspend fun emit(value: T)
}

/**
 * A flow whose values are what [block] emits. The block runs once for every `collect`, on the collecting coroutine; `emit` throws the
 * [kotlinx.coroutines.CancellationException] when that coroutine is cancelled.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CheckedFlow(\$0)")
public fun <T> flow(@BuilderInference block: suspend FlowCollector<T>.() -> Unit): Flow<T>

// The implementation owns the emit callback and does not expose it to
// arbitrary user code. Preserve immediate emissions for ordinary operators.
@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.UserFlow(\$0)")
internal fun <T> directFlow(@BuilderInference block: suspend FlowCollector<T>.() -> Unit): Flow<T>

/** Runs the flow, calling [action] with each value; returns when the flow is done. An exception of [action] goes out of the `emit` that handed over the value. */
@GoIntrinsic("\$0(ctx, \$1)")
public suspend fun <T> Flow<T>.collect(action: suspend (T) -> Unit)

/** Runs the flow for its effects (`onEach { } .collect()`). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowCollect(ctx, \$0)")
public suspend fun <T> Flow<T>.collect()

// ------------------------------------------------------------ operators: a new flow around the upstream one

/** The values of this flow transformed by [transform]. */
public inline fun <T, R> Flow<T>.map(crossinline transform: suspend (T) -> R): Flow<R> = directFlow {
    collect { value -> emit(transform(value)) }
}

/** The values for which [predicate] is true. */
public inline fun <T> Flow<T>.filter(crossinline predicate: suspend (T) -> Boolean): Flow<T> = directFlow {
    collect { value -> if (predicate(value)) emit(value) }
}

/** The same values; [action] is called with each before it is passed on. */
public inline fun <T> Flow<T>.onEach(crossinline action: suspend (T) -> Unit): Flow<T> = directFlow {
    collect { value ->
        action(value)
        emit(value)
    }
}

/** Each value is given to [transform], which may emit any number of values of the new flow (it has the new flow's `emit`). */
public inline fun <T, R> Flow<T>.transform(crossinline transform: suspend FlowCollector<R>.(value: T) -> Unit): Flow<R> = flow {
    collect { value -> transform(value) }
}

/** All values but the first [count]. Throws [IllegalArgumentException] for a negative count. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowDrop(\$0, \$1)")
public fun <T> Flow<T>.drop(count: Int): Flow<T>

/**
 * The first [count] values. After the last one the upstream is stopped (an internal panic that only this operator recovers, Kotlin's AbortFlowException):
 * the `finally` blocks of the upstream's body run, the body does not go on. Throws [IllegalArgumentException] for a count that is not positive.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowTake(\$0, \$1)")
public fun <T> Flow<T>.take(count: Int): Flow<T>

// ------------------------------------------------------------ terminal operators

/** The values in a list. */
public suspend inline fun <T> Flow<T>.toList(): List<T> {
    val result = mutableListOf<T>()
    collect { value -> result.add(value) }
    return result
}

/** The number of values. */
public suspend inline fun <T> Flow<T>.count(): Int {
    var n = 0
    collect { n++ }
    return n
}

/** The first value; the upstream is stopped after it. Throws [NoSuchElementException] for an empty flow. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowFirst(ctx, \$0)")
public suspend fun <T> Flow<T>.first(): T

/** Starts collecting the flow in a new child coroutine of [scope] and returns its [Job]. */
public inline fun <T> Flow<T>.launchIn(scope: CoroutineScope): Job = scope.launch { collect() }

/** The values of the list as a flow: each `collect` walks it again. */
public inline fun <T> List<T>.asFlow(): Flow<T> = directFlow {
    for (value in this@asFlow) emit(value)
}
