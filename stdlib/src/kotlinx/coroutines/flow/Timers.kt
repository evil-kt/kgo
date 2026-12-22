@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlinx.coroutines.flow

import gokotlin.internal.GoIntrinsic
import kotlin.time.Duration

@OverloadResolutionByLambdaReturnType
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowDebounce(\$0,\$1)")
public fun <T> Flow<T>.debounce(timeoutMillis: (T) -> Long): Flow<T>

public inline fun <T> Flow<T>.debounce(timeoutMillis: Long): Flow<T> {
    require(timeoutMillis >= 0)
    if (timeoutMillis == 0L) return this
    return debounce { _: T -> timeoutMillis }
}
public inline fun <T> Flow<T>.debounce(timeout: Duration): Flow<T> {
    require(timeout >= Duration.ZERO)
    return debounce(timeout.delayMillis())
}
@OverloadResolutionByLambdaReturnType
public inline fun <T> Flow<T>.debounce(crossinline timeout: (T) -> Duration): Flow<T> =
    debounce { v: T ->
        val d = timeout(v)
        require(d >= Duration.ZERO)
        d.delayMillis()
    }

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowSample(\$0,\$1)")
public fun <T> Flow<T>.sample(periodMillis: Long): Flow<T>
public inline fun <T> Flow<T>.sample(period: Duration): Flow<T> = sample(period.delayMillis())
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowTimeout(\$0,\$1)")
public fun <T> Flow<T>.timeout(timeout: Duration): Flow<T>
