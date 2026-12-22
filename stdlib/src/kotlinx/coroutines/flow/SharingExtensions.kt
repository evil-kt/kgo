@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlinx.coroutines.flow

import gokotlin.internal.GoIntrinsic
import kotlinx.coroutines.ExperimentalCoroutinesApi

@ExperimentalCoroutinesApi
public inline fun <T> SharedFlow<T>.asFlow(): Flow<T> = flow {
    this@asFlow.collect(this)
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnStateSubscription[\$T0](\$0, \$1)")
public fun <T> StateFlow<T>.onSubscription(action: suspend FlowCollector<T>.() -> Unit): StateFlow<T>

public suspend inline fun <T> SharedFlow<T>.collectLatest(noinline action: suspend (value: T) -> Unit): Nothing {
    (this as Flow<T>).collectLatest(action)
    error("SharedFlow never completes, this call should never return.")
}
