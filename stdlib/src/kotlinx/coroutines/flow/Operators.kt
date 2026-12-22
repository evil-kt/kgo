@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlinx.coroutines.flow

import gokotlin.internal.GoIntrinsic
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlin.sequences.Sequence
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

public inline fun <T> emptyFlow(): Flow<T> = directFlow { }
public inline fun <T> flowOf(value: T): Flow<T> = directFlow { emit(value) }
public inline fun <T> (() -> T).asFlow(): Flow<T> = directFlow { emit(this@asFlow()) }
public inline fun <T> (suspend () -> T).asFlow(): Flow<T> = directFlow { emit(this@asFlow()) }

public inline fun <T> Flow<T>.withIndex(): Flow<IndexedValue<T>> = directFlow {
    var index = 0
    this@withIndex.collect { item ->
        if (index < 0) throw ArithmeticException("Index overflow has happened.")
        emit(IndexedValue(index++, item))
    }
}

public inline fun <R : Any> Flow<*>.filterIsInstance(klass: kotlin.reflect.KClass<R>): Flow<R> = directFlow {
    this@filterIsInstance.collect { item ->
        if (klass.isInstance(item)) {
            @Suppress("UNCHECKED_CAST")
            emit(item as R)
        }
    }
}

public inline fun <T> flowOf(vararg elements: T): Flow<T> = directFlow { for (v in elements) emit(v) }
public inline fun <T> Iterable<T>.asFlow(): Flow<T> = directFlow { for (v in this@asFlow) emit(v) }
public inline fun <T> Iterator<T>.asFlow(): Flow<T> = directFlow { while (this@asFlow.hasNext()) emit(this@asFlow.next()) }
public inline fun <T> Sequence<T>.asFlow(): Flow<T> = directFlow { for (v in this@asFlow) emit(v) }
public inline fun <T> Array<out T>.asFlow(): Flow<T> = directFlow { for (v in this@asFlow) emit(v) }
public inline fun IntArray.asFlow(): Flow<Int> = directFlow { for (v in this@asFlow) emit(v) }
public inline fun LongArray.asFlow(): Flow<Long> = directFlow { for (v in this@asFlow) emit(v) }
public inline fun kotlin.ranges.IntRange.asFlow(): Flow<Int> = directFlow { for (v in this@asFlow) emit(v) }
public inline fun kotlin.ranges.LongRange.asFlow(): Flow<Long> = directFlow { for (v in this@asFlow) emit(v) }

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.EnsureCollector(\$0)", statement = true)
internal fun <T> FlowCollector<T>.ensureCollectorActive()

public suspend inline fun <T> FlowCollector<T>.emitAll(flow: Flow<T>) {
    ensureCollectorActive()
    flow.collect { emit(it) }
}
public suspend inline fun <T> FlowCollector<T>.emitAll(channel: ReceiveChannel<T>) {
    ensureCollectorActive()
    channel.consumeEach { emit(it) }
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ChannelAsFlow(\$0,false)")
public fun <T> ReceiveChannel<T>.receiveAsFlow(): Flow<T>

public inline fun <T> Flow<T>.filterNot(crossinline predicate:suspend (T)->Boolean):Flow<T> =
    filter { !predicate(it) }
public inline fun <T:Any> Flow<T?>.filterNotNull():Flow<T> = directFlow {
    collect { if (it != null) emit(it) }
}
public inline fun <reified R> Flow<*>.filterIsInstance():Flow<R> = directFlow {
    collect { if (it is R) emit(it) }
}
public inline fun <T,R:Any> Flow<T>.mapNotNull(crossinline transform:suspend (T)->R?):Flow<R> = directFlow {
    collect { value ->
        val result = transform(value)
        if (result != null) emit(result)
    }
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.TransformWhileRef(\$0,\$1)")
public fun <T,R> Flow<T>.transformWhile(
    @BuilderInference transform:suspend FlowCollector<R>.(value:T)->Boolean
): Flow<R>
public inline fun <T> Flow<T>.takeWhile(crossinline predicate:suspend (T)->Boolean):Flow<T> =
    transformWhile { v ->
        val keep = predicate(v)
        if (keep) emit(v)
        keep
    }
public inline fun <T> Flow<T>.dropWhile(crossinline predicate:suspend (T)->Boolean):Flow<T> = directFlow {
    var dropping = true
    collect { v ->
        if (dropping && !predicate(v)) dropping = false
        if (!dropping) emit(v)
    }
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DistinctRef(\$0)")
public fun <T> Flow<T>.distinctUntilChanged(): Flow<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DistinctWithRef(\$0,\$1)")
public fun <T> Flow<T>.distinctUntilChanged(areEquivalent: (T, T) -> Boolean): Flow<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DistinctByRef[\$T0,\$T1](\$0,\$1)")
public fun <T, K> Flow<T>.distinctUntilChangedBy(keySelector: (T) -> K): Flow<T>

public inline fun <T> Flow<T>.onStart(crossinline action:suspend FlowCollector<T>.()->Unit):Flow<T> = flow {
    action()
    emitAll(this@onStart)
}
public inline fun <T> Flow<T>.onEmpty(crossinline action:suspend FlowCollector<T>.()->Unit):Flow<T> = flow {
    var empty = true
    collect { empty = false; emit(it) }
    if (empty) action()
}
@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CompletionFailureRef(ctx,\$0,\$1,\$2)")
internal suspend fun <T> Flow<T>.completeFailure(cause:Throwable, action:suspend FlowCollector<T>.(Throwable?)->Unit)
public inline fun <T> Flow<T>.onCompletion(noinline action:suspend FlowCollector<T>.(Throwable?)->Unit):Flow<T> = flow {
    try { emitAll(this@onCompletion) }
    catch(e: Throwable) {
        try { this@onCompletion.completeFailure(e,action) }
        catch(second: Throwable) {
            if (second !== e) second.addSuppressed(e)
            throw second
        }
        throw e
    }
    action(null)
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowCatchCause(ctx,\$0,\$1.Emit)")
@PublishedApi internal suspend fun <T> Flow<T>.catchCause(collector: FlowCollector<T>):Throwable?
public inline fun <T> Flow<T>.catch(crossinline action:suspend FlowCollector<T>.(cause:Throwable)->Unit):Flow<T> = flow {
    val cause = this@catch.catchCause(this)
    if (cause != null) action(cause)
}
public inline fun <T> Flow<T>.retryWhen(
    crossinline predicate:suspend FlowCollector<T>.(cause:Throwable,attempt:Long)->Boolean
):Flow<T> = flow {
    var attempt = 0L
    while (true) {
        val cause = this@retryWhen.catchCause(this) ?: break
        if (!predicate(cause,attempt++)) throw cause
    }
}
public inline fun <T> Flow<T>.retry(
    retries:Long=Long.MAX_VALUE, crossinline predicate:suspend (cause:Throwable)->Boolean = { true }
):Flow<T> {
    require(retries>0)
    return retryWhen { cause,attempt -> attempt<retries && predicate(cause) }
}
public inline fun <T,R> Flow<T>.flatMapConcat(crossinline transform:suspend (T)->Flow<R>):Flow<R> = directFlow {
    collect { emitAll(transform(it)) }
}
public inline fun <T> Flow<Flow<T>>.flattenConcat():Flow<T> = flatMapConcat { it }

public inline fun <T,R> Flow<T>.runningFold(initial:R, crossinline operation:suspend (R,T)->R):Flow<R> = directFlow {
    var acc=initial
    emit(acc)
    collect { acc=operation(acc,it); emit(acc) }
}
public inline fun <T,R> Flow<T>.scan(initial:R,crossinline operation:suspend (R,T)->R):Flow<R> =
    runningFold(initial,operation)
public suspend inline fun <T,R> Flow<T>.fold(initial:R,crossinline operation:suspend (R,T)->R):R {
    var acc=initial
    collect { acc=operation(acc,it) }
    return acc
}
@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowCollectWhile(ctx, \$0, \$1)")
internal suspend fun <T> Flow<T>.collectWhile(predicate: suspend (T) -> Boolean)

@Suppress("UNCHECKED_CAST")
public suspend inline fun <T> Flow<T>.first(crossinline predicate: suspend (T) -> Boolean): T {
    var found = false
    var result: T? = null
    collectWhile { value ->
        if (predicate(value)) {
            result = value
            found = true
            false
        } else {
            true
        }
    }
    if (!found) throw NoSuchElementException("Expected at least one element matching the predicate")
    return result as T
}

public suspend inline fun <T> Flow<T>.firstOrNull(): T? {
    var result: T? = null
    collectWhile { value ->
        result = value
        false
    }
    return result
}
public suspend inline fun <T> Flow<T>.firstOrNull(crossinline predicate:suspend (T)->Boolean):T? =
    filter(predicate).firstOrNull()
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowSingle(ctx,\$0)")
public suspend fun <T> Flow<T>.single():T
public suspend inline fun <T> Flow<T>.singleOrNull(): T? {
    var result: T? = null
    var seen = false
    collectWhile { value ->
        if (seen) {
            result = null
            false
        } else {
            result = value
            seen = true
            true
        }
    }
    return result
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowLast(ctx,\$0)")
public suspend fun <T> Flow<T>.last():T
public suspend inline fun <T> Flow<T>.lastOrNull():T? {
    var value:T? = null
    collect { value = it }
    return value
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowReduce[\$T0, \$T1](ctx,\$0,\$1)",
    unitTarget="`github.com/evil-kt/kgo/rt`.FlowReduceUnit[\$T1](ctx,\$0,\$1)")
public suspend fun <S, T : S> Flow<T>.reduce(operation: suspend (accumulator: S, value: T) -> S): S
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowRunningReduce(\$0,\$1)",
    unitTarget="`github.com/evil-kt/kgo/rt`.FlowRunningReduceUnit(\$0,\$1)")
public fun <T> Flow<T>.runningReduce(operation:suspend (accumulator:T,value:T)->T):Flow<T>
public suspend inline fun <T,C:MutableCollection<in T>> Flow<T>.toCollection(destination:C):C {
    collect {destination.add(it)}
    return destination
}
public suspend inline fun <T> Flow<T>.toList(destination:MutableList<T>):List<T>{
    collect {destination.add(it)}
    return destination
}
public suspend inline fun <T> Flow<T>.toSet(destination:MutableSet<T> = mutableSetOf()):Set<T>{
    collect {destination.add(it)}
    return destination
}
public suspend inline fun <T> Flow<T>.count(crossinline predicate:suspend (T)->Boolean):Int {
    var n=0
    collect { if(predicate(it))n++ }
    return n
}
public suspend inline fun <T> Flow<T>.collectIndexed(crossinline action:suspend (Int,T)->Unit) {
    var i=0
    collect { action(i++,it) }
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CancellableFlow(\$0)")
public fun <T> Flow<T>.cancellable(): Flow<T>
