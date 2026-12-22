@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlinx.coroutines.flow

import gokotlin.internal.GoIntrinsic

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.PairFlow(\$0,\$1,\$2,\$3)",
    unitTarget = "`github.com/evil-kt/kgo/rt`.PairFlowUnit(\$0,\$1,\$2,\$3)")
internal fun <R,A,B> pairFlow(left: Flow<A>, right:Flow<B>, zip:Boolean, transform:suspend (A,B)->R):Flow<R>

public inline fun <T1,T2,R> Flow<T1>.zip(other: Flow<T2>, noinline transform:suspend (T1,T2)->R):Flow<R> =
    pairFlow(this,other,true,transform)
public inline fun <T1,T2,R> Flow<T1>.combine(flow: Flow<T2>, noinline transform:suspend (T1,T2)->R):Flow<R> =
    pairFlow(this,flow,false,transform)
public inline fun <T1,T2,R> combine(flow: Flow<T1>, flow2: Flow<T2>, noinline transform:suspend (T1,T2)->R):Flow<R> =
    pairFlow(flow,flow2,false,transform)
public inline fun <T1,T2,R> Flow<T1>.combineTransform(
    flow:Flow<T2>, @BuilderInference crossinline transform:suspend FlowCollector<R>.(T1,T2)->Unit
):Flow<R> = combine(flow) { a,b -> a to b }.transform { transform(it.first,it.second) }
public inline fun <T1,T2,R> combineTransform(
    flow:Flow<T1>, flow2:Flow<T2>, @BuilderInference crossinline transform:suspend FlowCollector<R>.(T1,T2)->Unit
):Flow<R> = flow.combineTransform(flow2,transform)

// All overloads with three or more upstreams share one collection scope.
// Each call to the transform receives a fresh snapshot of the latest items.
@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CombineViews[\$T0](\$0)")
internal fun <T> latestValues(flows: Array<out Flow<T>>): Flow<Array<T>>

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Widen[\$T0](\$0)")
internal fun <T> latestElement(value: Any?): T

public inline fun <T1, T2, T3, R> combine(
    flow: Flow<T1>, flow2: Flow<T2>, flow3: Flow<T3>,
    crossinline transform: suspend (T1, T2, T3) -> R
): Flow<R> {
    val sources = arrayOf<Flow<Any?>>(flow, flow2, flow3)
    return latestValues(sources).map { values ->
        transform(latestElement<T1>(values[0]), latestElement<T2>(values[1]), latestElement<T3>(values[2]))
    }
}

public inline fun <T1, T2, T3, R> combineTransform(
    flow: Flow<T1>, flow2: Flow<T2>, flow3: Flow<T3>,
    @BuilderInference crossinline transform: suspend FlowCollector<R>.(T1, T2, T3) -> Unit
): Flow<R> {
    val sources = arrayOf<Flow<Any?>>(flow, flow2, flow3)
    return latestValues(sources).transform { values ->
        transform(latestElement<T1>(values[0]), latestElement<T2>(values[1]), latestElement<T3>(values[2]))
    }
}

public inline fun <T1, T2, T3, T4, R> combine(
    flow: Flow<T1>, flow2: Flow<T2>, flow3: Flow<T3>, flow4: Flow<T4>,
    crossinline transform: suspend (T1, T2, T3, T4) -> R
): Flow<R> {
    val sources = arrayOf<Flow<Any?>>(flow, flow2, flow3, flow4)
    return latestValues(sources).map { values ->
        transform(latestElement<T1>(values[0]), latestElement<T2>(values[1]), latestElement<T3>(values[2]), latestElement<T4>(values[3]))
    }
}

public inline fun <T1, T2, T3, T4, R> combineTransform(
    flow: Flow<T1>, flow2: Flow<T2>, flow3: Flow<T3>, flow4: Flow<T4>,
    @BuilderInference crossinline transform: suspend FlowCollector<R>.(T1, T2, T3, T4) -> Unit
): Flow<R> {
    val sources = arrayOf<Flow<Any?>>(flow, flow2, flow3, flow4)
    return latestValues(sources).transform { values ->
        transform(latestElement<T1>(values[0]), latestElement<T2>(values[1]), latestElement<T3>(values[2]), latestElement<T4>(values[3]))
    }
}

public inline fun <T1, T2, T3, T4, T5, R> combine(
    flow: Flow<T1>, flow2: Flow<T2>, flow3: Flow<T3>, flow4: Flow<T4>, flow5: Flow<T5>,
    crossinline transform: suspend (T1, T2, T3, T4, T5) -> R
): Flow<R> {
    val sources = arrayOf<Flow<Any?>>(flow, flow2, flow3, flow4, flow5)
    return latestValues(sources).map { values ->
        transform(latestElement<T1>(values[0]), latestElement<T2>(values[1]), latestElement<T3>(values[2]), latestElement<T4>(values[3]), latestElement<T5>(values[4]))
    }
}

public inline fun <T1, T2, T3, T4, T5, R> combineTransform(
    flow: Flow<T1>, flow2: Flow<T2>, flow3: Flow<T3>, flow4: Flow<T4>, flow5: Flow<T5>,
    @BuilderInference crossinline transform: suspend FlowCollector<R>.(T1, T2, T3, T4, T5) -> Unit
): Flow<R> {
    val sources = arrayOf<Flow<Any?>>(flow, flow2, flow3, flow4, flow5)
    return latestValues(sources).transform { values ->
        transform(latestElement<T1>(values[0]), latestElement<T2>(values[1]), latestElement<T3>(values[2]), latestElement<T4>(values[3]), latestElement<T5>(values[4]))
    }
}

public inline fun <reified T, R> combine(
    vararg flows: Flow<T>, crossinline transform: suspend (Array<T>) -> R
): Flow<R> = latestValues(flows).map { transform(it) }

public inline fun <reified T, R> combineTransform(
    vararg flows: Flow<T>, @BuilderInference crossinline transform: suspend FlowCollector<R>.(Array<T>) -> Unit
): Flow<R> = latestValues(flows).transform { transform(it) }

public inline fun <reified T, R> combine(
    flows: Iterable<Flow<T>>, crossinline transform: suspend (Array<T>) -> R
): Flow<R> = latestValues(flows.toList().toTypedArray()).map { transform(it) }

public inline fun <reified T, R> combineTransform(
    flows: Iterable<Flow<T>>, @BuilderInference crossinline transform: suspend FlowCollector<R>.(Array<T>) -> Unit
): Flow<R> = latestValues(flows.toList().toTypedArray()).transform { transform(it) }
