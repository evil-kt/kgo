@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")
package kotlinx.coroutines

import kotlin.coroutines.CoroutineContext
import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

// This constant is supplied by the target, not the running application.
@PublishedApi
@GoIntrinsic("(false)")
internal fun legacyCoroutineApi(): Boolean

public class CoroutineName : kotlin.coroutines.AbstractCoroutineContextElement {
    public companion object Key : CoroutineContext.Key<CoroutineName>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCoroutineName(\$0)")
    public constructor(name: String) : super(CoroutineName)
    @get:GoIntrinsic("\$0.Name")
    public val name: String

    public inline operator fun component1(): String = name
    public inline fun copy(name: String = this.name): CoroutineName = CoroutineName(name)
}

public interface CoroutineExceptionHandler : CoroutineContext.Element {
    public companion object Key : CoroutineContext.Key<CoroutineExceptionHandler>
    @GoIntrinsic("\$0.HandleException(\$1, \$2)", statement = true)
    public fun handleException(context: CoroutineContext, exception: Throwable)
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewFailureHandler(\$0)")
public fun CoroutineExceptionHandler(handler: (CoroutineContext, Throwable) -> Unit): CoroutineExceptionHandler

@GoRuntime("Disposable", pointer = false)
public interface DisposableHandle {
    @GoIntrinsic("\$0.Dispose()", statement = true)
    public fun dispose()
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewDisposable(\$0)")
public fun DisposableHandle(block: () -> Unit): DisposableHandle

public interface CompletableJob : Job {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Complete(\$0, nil)")
    public fun complete(): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Complete(\$0, \$1)")
    public fun completeExceptionally(exception: Throwable): Boolean
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewJob(nil, false)")
public fun Job(): CompletableJob
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewJob(\$0, false)")
public fun Job(parent: Job?): CompletableJob
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewJob(nil, true)")
public fun SupervisorJob(): CompletableJob
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewJob(\$0, true)")
public fun SupervisorJob(parent: Job?): CompletableJob
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ScopeFor(\$0)")
public fun CoroutineScope(context: CoroutineContext): CoroutineScope

public interface CompletableDeferred<T> : Deferred<T> {
    @GoIntrinsic("\$0.Complete(\$1)")
    public fun complete(value: T): Boolean
    @GoIntrinsic("\$0.CompleteExceptionally(\$1)")
    public fun completeExceptionally(exception: Throwable): Boolean
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCompletable[\$T0](nil)")
public fun <T> CompletableDeferred(): CompletableDeferred<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCompletable[\$T0](\$0)")
public fun <T> CompletableDeferred(parent: Job?): CompletableDeferred<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Completed[\$T0](\$0)")
public fun <T> CompletableDeferred(value: T): CompletableDeferred<T>

@get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.CurrentJob(\$0)")
public val CoroutineContext.job: Job get() = throw NotImplementedError("intrinsic")

@GoIntrinsic("\$0.Cancel()", statement = true)
public fun CoroutineScope.cancel()
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CancelChildrenWith(\$0, \$1)", statement = true)
public fun Job.cancelChildren(cause: CancellationException? = null)
public inline fun CoroutineContext.cancelChildren(cause: CancellationException? = null) { this[Job]?.cancelChildren(cause) }
public inline fun CoroutineContext.cancel(cause: CancellationException? = null) { this[Job]?.cancel(cause) }
public inline fun CoroutineScope.cancel(cause: CancellationException?) { coroutineContext.job.cancel(cause) }
public inline fun CoroutineScope.cancel(message: String, cause: Throwable? = null) { cancel(CancellationException(message,cause)) }
public inline fun Job.cancel(message: String, cause: Throwable? = null) { cancel(CancellationException(message,cause)) }

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.EnsureJobActive(\$0)", statement = true)
public fun Job.ensureActive()

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ScopePlus(\$0,\$1)")
public operator fun CoroutineScope.plus(context: CoroutineContext): CoroutineScope
@ExperimentalCoroutinesApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCoroutineContext(\$0,\$1)")
public fun CoroutineScope.newCoroutineContext(context: CoroutineContext): CoroutineContext

public inline fun <T> CompletableDeferred<T>.completeWith(result: Result<T>): Boolean =
    if (result.isSuccess) complete(result.getOrThrow()) else completeExceptionally(result.exceptionOrNull()!!)

public enum class CoroutineStart { DEFAULT, LAZY, ATOMIC, UNDISPATCHED }

@GoIntrinsic("\$0.LaunchStart(nil, \$1, \$2)")
public fun CoroutineScope.launch(start:CoroutineStart,block:suspend CoroutineScope.()->Unit):Job
@GoIntrinsic("\$0.LaunchStart(\$1, \$2, \$3)")
public fun CoroutineScope.launch(context:CoroutineContext,start:CoroutineStart,block:suspend CoroutineScope.()->Unit):Job
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AsyncStart(\$0, nil, \$1, \$2)", unitTarget="`github.com/evil-kt/kgo/rt`.AsyncStartUnit(\$0, nil, \$1, \$2)")
public fun <T> CoroutineScope.async(start:CoroutineStart,block:suspend CoroutineScope.()->T):Deferred<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AsyncStart(\$0, \$1, \$2, \$3)", unitTarget="`github.com/evil-kt/kgo/rt`.AsyncStartUnit(\$0, \$1, \$2, \$3)")
public fun <T> CoroutineScope.async(context:CoroutineContext,start:CoroutineStart,block:suspend CoroutineScope.()->T):Deferred<T>

@ExperimentalCoroutinesApi
@GoRuntime("CopyableThrowable", pointer = false)
public interface CopyableThrowable<T : Throwable> {
    @GoIntrinsic("\$0.CreateCopy()")
    public fun createCopy(): T?
}

@InternalCoroutinesApi
public class CompletionHandlerException : RuntimeException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCompletionHandlerException(\$0, \$1)")
    public constructor(message: String, cause: Throwable) : super(message,cause)
}

internal class DispatchException : Exception {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewDispatchException(\$0, \$1, \$2)")
    internal constructor(cause: Throwable, dispatcher: CoroutineDispatcher, context: CoroutineContext) :
        super("Dispatch failed", cause)
    @get:GoIntrinsic("\$0.Cause()")
    public override val cause: Throwable
}
