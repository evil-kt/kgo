package kotlinx.coroutines.intrinsics

import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*

/** Deliver an immediate result here. A suspended continuation already
 * owns the right to notify completion later. */
@Suppress("UNCHECKED_CAST")
internal inline fun <T> (suspend () -> T).startCoroutineUnintercepted(completion: Continuation<T>) {
    val value = try {
        startCoroutineUninterceptedOrReturn(completion)
    } catch (failure: Throwable) {
        completion.resumeWithException(failure)
        return
    }
    if (value !== COROUTINE_SUSPENDED) completion.resume(value as T)
}
