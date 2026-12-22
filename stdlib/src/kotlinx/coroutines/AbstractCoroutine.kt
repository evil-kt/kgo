@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT")

package kotlinx.coroutines

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext

/** A continuation, job and scope sharing one lifetime. Its completion
 * callbacks are notifications, not a second state machine. */
@InternalCoroutinesApi
@GoRuntime("AbstractCoroutine", pointer = false)
public abstract class AbstractCoroutine<in T>(
    parentContext: CoroutineContext,
    initParentJob: Boolean,
    active: Boolean
) : Job, Continuation<T>, CoroutineScope {
    @get:GoIntrinsic("\$0.Context()")
    public final override val context: CoroutineContext

    @get:GoIntrinsic("\$0.CoroutineContext()")
    public override val coroutineContext: CoroutineContext

    @GoIntrinsic("\$0.ResumeWith(\$1)", statement = true)
    public final override fun resumeWith(result: Result<T>)

    @GoIntrinsic("\$0.CancelCoroutine(\$1)")
    public fun cancelCoroutine(cause: Throwable?): Boolean

    protected open fun onStart() {}
    protected open fun onCancelling(cause: Throwable?) {}
    protected open fun onCompleted(value: T) {}
    protected open fun onCancelled(cause: Throwable, handled: Boolean) {}

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.StartAbstract(\$0,\$1,\$2,\$3)",
        unitTarget = "`github.com/evil-kt/kgo/rt`.StartAbstractUnit(\$0,\$1,\$2,\$3)")
    public fun <R> start(start: CoroutineStart, receiver: R, block: suspend R.() -> T)

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.JobKey")
    override val key: CoroutineContext.Key<*>
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnJoin(\$0)")
    override val onJoin: kotlinx.coroutines.selects.SelectClause0
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.JobParent(\$0)")
    override val parent: Job?
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.JobChildren(\$0)")
    override val children: kotlin.sequences.Sequence<Job>
    @get:GoIntrinsic("\$0.IsActive()")
    override val isActive: Boolean
    @get:GoIntrinsic("\$0.IsCompleted()")
    override val isCompleted: Boolean
    @get:GoIntrinsic("\$0.IsCancelled()")
    override val isCancelled: Boolean
    @GoIntrinsic("\$0.Start()")
    override fun start(): Boolean
    @GoIntrinsic("\$0.Cancel()", statement = true)
    override fun cancel()
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CancelJob(\$0, \$1)", statement = true)
    override fun cancel(cause: CancellationException?)
    @GoIntrinsic("\$0.Join(ctx)")
    override suspend fun join()
    @GoIntrinsic("\$0.CancelAndJoin(ctx)")
    override suspend fun cancelAndJoin()
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnJobCompletion(\$0, \$1)")
    override fun invokeOnCompletion(handler: CompletionHandler): DisposableHandle
    @InternalCoroutinesApi
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnJobCompletionAt(\$0,\$1,\$2,\$3)")
    override fun invokeOnCompletion(onCancelling: Boolean, invokeImmediately: Boolean, handler: CompletionHandler): DisposableHandle
    @InternalCoroutinesApi
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.JobCancellation(\$0)")
    override fun getCancellationException(): CancellationException
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
    override fun toString(): String
}
