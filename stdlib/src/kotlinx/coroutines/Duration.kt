package kotlinx.coroutines

import kotlin.contracts.*

import kotlin.time.Duration

@PublishedApi
internal inline fun Duration.toDelayMillis(): Long = delayMillis()

public suspend inline fun delay(duration: Duration) { delay(duration.toDelayMillis()) }
public suspend inline fun <T> withTimeout(timeout: Duration, noinline block: suspend CoroutineScope.() -> T): T {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return withTimeout(timeout.toDelayMillis(), block)
}
public suspend inline fun <T> withTimeoutOrNull(timeout: Duration, noinline block: suspend CoroutineScope.() -> T): T? =
    withTimeoutOrNull(timeout.toDelayMillis(), block)
