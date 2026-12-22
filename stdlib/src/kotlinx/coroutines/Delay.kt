@file:Suppress("MUST_BE_INITIALIZED", "NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY")
package kotlinx.coroutines

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.coroutines.CoroutineContext

/** A dispatcher can schedule suspensions and timeouts on its own clock. */
@InternalCoroutinesApi
@GoRuntime("DelayProvider", pointer = false)
public interface Delay {
    @GoIntrinsic("\$0.ScheduleResumeAfterDelay(\$1,\$2)", statement = true)
    public fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>)

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.DispatchTimeout(\$0,\$1,\$2,\$3)")
    public fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle =
        defaultTimeout(timeMillis, block)
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DefaultTimeout(\$0,\$1)")
private fun defaultTimeout(timeMillis: Long, block: Runnable): DisposableHandle

/** Event loops are owned by the active continuation, not a Go OS thread. */
@GoRuntime("CoroutineEventLoop")
internal class EventLoop private constructor() {
    @GoIntrinsic("\$0.ProcessNextEvent()")
    internal fun processNextEvent(): Long
}

internal object ThreadLocalEventLoop {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CurrentEventLoop(ctx)")
    internal suspend fun currentOrNull(): EventLoop?
}
