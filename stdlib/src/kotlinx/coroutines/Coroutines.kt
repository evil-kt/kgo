// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlinx.coroutines

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.coroutines.CoroutineContext

// The mixed compiler lowers suspend calls to resumable frames. The first
// Go parameter carries the current frame or a context at a foreign boundary.
// StateMachines routes the Kotlin entry points to the event-loop scheduler.

/**
 * The scope of a coroutine: the Go `*rt.Scope` (TypeMapper, as `Lazy` is a `*rt.Lazy`). The receiver of the blocks of [runBlocking], [coroutineScope],
 * [supervisorScope], [launch] and [async]: it is the node of the tree of coroutines, so a coroutine launched in it is a child that the scope waits for.
 */
public interface CoroutineScope {
    @get:GoIntrinsic("\$0.Context()")
    public val coroutineContext: CoroutineContext
}

@DelicateCoroutinesApi
@GoRuntime("Scope", singleton = "GlobalScope")
public object GlobalScope : CoroutineScope {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.EmptyContext")
    override val coroutineContext: CoroutineContext get() = kotlin.coroutines.EmptyCoroutineContext
}

public typealias CompletionHandler = (cause: Throwable?) -> Unit

/**
 * Runs an event loop until [block] and all its children have completed.
 * The first failure escapes after the remaining children have finished cleanup.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.RunBlocking(\$0)", unitTarget = "`github.com/evil-kt/kgo/rt`.RunBlockingUnit(\$0)")
public fun <T> runBlocking(block: suspend CoroutineScope.() -> T): T

/**
 * Runs [block] in a new scope that is a child of the calling coroutine and returns when the block and every coroutine launched in it have ended: the
 * block's result. The first failure (of the block or a child) cancels the scope, so that the other children stop at their next suspension point, and
 * is thrown here, the same object; later failures are in its `suppressed`. A [CancellationException] of a cancelled child is no failure.
 */
public suspend inline fun <R> coroutineScope(noinline block: suspend CoroutineScope.() -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return nativeCoroutineScope(block)
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CoroutineScope(ctx, \$0)", unitTarget = "`github.com/evil-kt/kgo/rt`.CoroutineScopeUnit(ctx, \$0)")
internal suspend fun <R> nativeCoroutineScope(block: suspend CoroutineScope.() -> R): R

/**
 * Like [coroutineScope], but the failure of a child does not cancel the scope or the other children: a failing [launch] goes to the
 * coroutine exception handler and the rest goes on; a failing [async] throws at its [Deferred.await].
 * An exception of the block itself fails the scope as usual.
 */
public suspend inline fun <R> supervisorScope(noinline block: suspend CoroutineScope.() -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return nativeSupervisorScope(block)
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SupervisorScope(ctx, \$0)", unitTarget = "`github.com/evil-kt/kgo/rt`.SupervisorScopeUnit(ctx, \$0)")
internal suspend fun <R> nativeSupervisorScope(block: suspend CoroutineScope.() -> R): R

/**
 * A coroutine started by [launch] or [async], the Go interface `rt.Job` (nil is null). It cannot be implemented. A [Deferred] is a Job.
 */
public interface Job : kotlin.coroutines.CoroutineContext.Element {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnJoin(\$0)")
    public val onJoin: kotlinx.coroutines.selects.SelectClause0

    public companion object Key : kotlin.coroutines.CoroutineContext.Key<Job>
    @GoIntrinsic("\$0.Start()")
    public fun start():Boolean
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.JobParent(\$0)")
    public val parent: Job?
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.JobChildren(\$0)")
    public val children: kotlin.sequences.Sequence<Job>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnJobCompletion(\$0, \$1)")
    public fun invokeOnCompletion(handler: (Throwable?) -> Unit): DisposableHandle
    @InternalCoroutinesApi
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnJobCompletionAt(\$0,\$1,\$2,\$3)")
    public fun invokeOnCompletion(onCancelling: Boolean = false, invokeImmediately: Boolean = true, handler: CompletionHandler): DisposableHandle
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CancelJob(\$0, \$1)", statement = true)
    public fun cancel(cause: CancellationException?)

    @InternalCoroutinesApi
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.JobCancellation(\$0)")
    public fun getCancellationException(): CancellationException
    /** `isActive`: started, not completed and not cancelled. */
    @get:GoIntrinsic("\$0.IsActive()")
    public val isActive: Boolean

    /** `isCompleted`: the coroutine and its children have ended, however (normally, failed or cancelled). */
    @get:GoIntrinsic("\$0.IsCompleted()")
    public val isCompleted: Boolean

    /** `isCancelled`: cancelled or failed; true while its children still unwind, false after a normal completion. */
    @get:GoIntrinsic("\$0.IsCancelled()")
    public val isCancelled: Boolean

    /** Waits for the coroutine and its children to end. It does not throw the coroutine's failure (its scope does); it throws a [CancellationException] when the caller is cancelled first. */
    @GoIntrinsic("\$0.Join(ctx)")
    public suspend fun join()

    /** Cancels the coroutine and its children with a [CancellationException]: they stop at their next suspension point. Cancelling a child does not cancel its parent. */
    @GoIntrinsic("\$0.Cancel()")
    public fun cancel()

    /** [cancel] and then [join]. */
    @GoIntrinsic("\$0.CancelAndJoin(ctx)")
    public suspend fun cancelAndJoin()
}

/** A [Job] with a result, `*rt.Deferred[T]`. */
public interface Deferred<out T> : Job {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnAwait(\$0)")
    public val onAwait: kotlinx.coroutines.selects.SelectClause1<T>

    /**
     * The result, waiting for it. When the coroutine failed it throws that exception (the same object), when it was cancelled a [CancellationException].
     * In a [coroutineScope] a failed `async` has failed the scope as well, also when the exception is caught here.
     */
    @GoIntrinsic("\$0.Await(ctx)")
    public suspend fun await(): T
    @GoIntrinsic("\$0.GetCompleted()")
    public fun getCompleted(): T

    @GoIntrinsic("\$0.GetCompletionExceptionOrNull()")
    public fun getCompletionExceptionOrNull(): Throwable?
}

/**
 * Starts [block] as a child coroutine of this scope and returns its [Job] at once; the scope does not end before the child has.
 * A failure of the child fails the scope (except in a [supervisorScope]). A scope that is cancelled already does not start it.
 */
@GoIntrinsic("\$0.Launch(\$1)")
public fun CoroutineScope.launch(block: suspend CoroutineScope.() -> Unit): Job

/** Like [launch], with a result: [Deferred.await] waits for it. The failure of the block also fails the scope, but is thrown by `await` as well. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Async(\$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.AsyncUnit(\$0, \$1)")
public fun <T> CoroutineScope.async(block: suspend CoroutineScope.() -> T): Deferred<T>

/** `awaitAll(d1, d2)`: the results in the order of the arguments; the first failure is thrown. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AwaitAll(ctx, \$0)")
public suspend fun <T> awaitAll(vararg deferreds: Deferred<T>): List<T>

/** `list.awaitAll()`. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AwaitAllList(ctx, \$0)")
public suspend fun <T> Collection<Deferred<T>>.awaitAll(): List<T>

/** `joinAll(j1, j2)`: [Job.join] of each. A spread (`joinAll(*jobs)`) is not supported (a Go slice of `Deferred` is no `[]Job`): use `jobs.toList().joinAll()`. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.JoinAll(ctx, \$0)")
public suspend fun joinAll(vararg jobs: Job)

/** `jobs.joinAll()`, also of a `List<Deferred<T>>` (P-135, Q259). */
public suspend inline fun Collection<Job>.joinAll() {
    for (j in this) j.join()
}

/**
 * Suspends until the coroutine is cancelled and then throws the [CancellationException]; it never returns normally. What a child that has nothing to do
 * until its scope ends does (and the building block of the tests of cancellation).
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AwaitCancellation(ctx)")
public suspend fun awaitCancellation(): Nothing

/** The standard cancellation type is shared across low-level continuations and jobs. */
public typealias CancellationException = kotlin.coroutines.cancellation.CancellationException

// Native traces are retained on the original exception. No JVM copy is
// created along a continuation chain.
internal const val RECOVER_STACK_TRACES: Boolean = false

internal class JobCancellationException : CancellationException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewJobCancellationException(\$0,\$1,\$2)")
    internal constructor(message: String, cause: Throwable?, job: Job) : super(message)
    @get:GoIntrinsic("\$0.CancelledJob()")
    internal val job: Job
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCancellationException(\$0, \$1)")
public fun CancellationException(message: String?, cause: Throwable?): CancellationException

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCancellationExceptionCause(\$0)")
public fun CancellationException(cause: Throwable?): CancellationException

/** The [CancellationException] of a timeout (`withTimeout`, P-29). Only the class is declared here. */
@OptIn(ExperimentalCoroutinesApi::class)
public open class TimeoutCancellationException : CancellationException, CopyableThrowable<TimeoutCancellationException> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewTimeoutForJob(\$0,\$1)")
    internal constructor(message: String, coroutine: Job) : super(message)
    @get:GoIntrinsic("\$0.TimeoutJob()")
    internal val coroutine: Job?

    @GoIntrinsic("\$0.CreateCopy()")
    public override fun createCopy(): TimeoutCancellationException

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewTimeoutCancellationException(nil, nil)")
    public constructor() : super()

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewTimeoutCancellationException(\$0, nil)")
    public constructor(message: String?) : super(message)

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewTimeoutCancellationException(\$0, \$1)")
    public constructor(message: String?, cause: Throwable?) : super(message)

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewTimeoutCancellationExceptionCause(\$0)")
    public constructor(cause: Throwable?) : super(cause?.toString())
}

// ------------------------------------------------------------ cancellation, time (P-29, ADR-0029 section 4)

/**
 * Dispatchers select the queue used to resume continuations. A parked
 * coroutine releases its worker until the next resumption.
 */
public abstract class CoroutineDispatcher :
    kotlin.coroutines.AbstractCoroutineContextElement(kotlin.coroutines.ContinuationInterceptor),
    kotlin.coroutines.ContinuationInterceptor {
    public companion object Key : CoroutineContext.Key<CoroutineDispatcher>

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.InterceptContinuation(\$0, \$1)")
    public final override fun <T> interceptContinuation(
        continuation: kotlin.coroutines.Continuation<T>
    ): kotlin.coroutines.Continuation<T>

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.IsDispatchNeeded(\$0, \$1)")
    public open fun isDispatchNeeded(context: CoroutineContext): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReleaseContinuation(\$0, \$1)", statement = true)
    public override fun releaseInterceptedContinuation(continuation: kotlin.coroutines.Continuation<*>)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.DispatchOn(\$0, \$1, \$2)")
    public abstract fun dispatch(context: CoroutineContext, block: Runnable)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.DispatchYieldOn(\$0, \$1, \$2)")
    public open fun dispatchYield(context: CoroutineContext, block: Runnable)

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.LimitedDispatcher(\$0, \$1)")
    public open fun limitedParallelism(parallelism: Int): CoroutineDispatcher

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NamedLimitedDispatcher(\$0, \$1, \$2)")
    public open fun limitedParallelism(parallelism: Int, name: String? = null): CoroutineDispatcher
}

public fun interface Runnable {
    @GoIntrinsic("\$0.Run()")
    public fun run()
}

/** `Dispatchers.Default`, `.IO` and `.Unconfined`: available to [launch], [async] and [withContext]. */
@get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.DispatchersUnconfined")
internal val Unconfined: CoroutineDispatcher

public object Dispatchers {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MainDispatcher()")
    public val Main: MainCoroutineDispatcher

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.DispatchersDefault")
    public val Default: CoroutineDispatcher

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.DispatchersIO")
    public val IO: CoroutineDispatcher

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.DispatchersUnconfined")
    public val Unconfined: CoroutineDispatcher
}

/**
 * `withContext(NonCancellable) { … }` runs its block with a context that the cancellation of the caller does not reach: a `finally` of a cancelled coroutine
 * can suspend (clean up with [delay], a channel, ...) there. Read as a value it is `rt.NonCancellable` (IrToGo).
 */
public object NonCancellable : Job {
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

/** Like [launch], with the supplied context added to the scope. */
@GoIntrinsic("\$0.LaunchOn(\$1, \$2)")
public fun CoroutineScope.launch(context: CoroutineContext, block: suspend CoroutineScope.() -> Unit): Job

/** Like [async], with the supplied context added to the scope. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AsyncOn(\$0, \$1, \$2)", unitTarget = "`github.com/evil-kt/kgo/rt`.AsyncOnUnit(\$0, \$1, \$2)")
public fun <T> CoroutineScope.async(context: CoroutineContext, block: suspend CoroutineScope.() -> T): Deferred<T>

/**
 * Runs [block] in a scope like [coroutineScope]. [NonCancellable] runs the block with a context that is not cancelled when the
 * caller is, so that a `finally` can still suspend.
 */
public suspend inline fun <T> withContext(context: CoroutineContext, noinline block: suspend CoroutineScope.() -> T): T {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return nativeWithContext(context, block)
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.WithContext(ctx, \$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.WithContextUnit(ctx, \$0, \$1)")
internal suspend fun <T> nativeWithContext(context: CoroutineContext, block: suspend CoroutineScope.() -> T): T

/** The context of the calling coroutine: the `ctx` of the Go function. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CurrentContext(ctx)")
public suspend fun currentCoroutineContext(): CoroutineContext

/**
 * `isActive`: false once the coroutine is cancelled (by [Job.cancel], a failing sibling, a timeout or its parent). Cancellation is cooperative: a loop that
 * does not suspend only stops if it looks at this, as Go cannot interrupt it.
 */
@get:GoIntrinsic("\$0.IsActive()")
public val CoroutineScope.isActive: Boolean
    get() = throw NotImplementedError("intrinsic")

/** `isActive` of a context, e.g. of [currentCoroutineContext]. */
@get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.IsActive(\$0)")
public val CoroutineContext.isActive: Boolean
    get() = throw NotImplementedError("intrinsic")

/** Throws the [CancellationException] when the coroutine is cancelled; returns otherwise. */
@GoIntrinsic("\$0.EnsureActive()")
public fun CoroutineScope.ensureActive(): Unit

/** [ensureActive] of a context: `currentCoroutineContext().ensureActive()`. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.EnsureActive(\$0)")
public fun CoroutineContext.ensureActive(): Unit

/** Suspends for [timeMillis] milliseconds, or throws a [CancellationException] when the coroutine is cancelled first. The timer is stopped either way. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Delay(ctx, \$0)")
public suspend fun delay(timeMillis: Long)

/** A suspension point that lets other continuations run and it throws when the coroutine is cancelled. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Yield(ctx)")
public suspend fun yield()

/**
 * Runs [block] like [coroutineScope] and throws a [TimeoutCancellationException] when it has not ended after [timeMillis] milliseconds: the block is
 * cancelled, so it ends at its next suspension point. A timeout of this scope cancels nothing outside of it.
 */
public suspend inline fun <T> withTimeout(timeMillis: Long, noinline block: suspend CoroutineScope.() -> T): T {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return nativeWithTimeout(timeMillis, block)
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.WithTimeout(ctx, \$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.WithTimeoutUnit(ctx, \$0, \$1)")
internal suspend fun <T> nativeWithTimeout(timeMillis: Long, block: suspend CoroutineScope.() -> T): T

/** Like [withTimeout], but the result is null when the timeout came first. */
public suspend inline fun <T> withTimeoutOrNull(timeMillis: Long, noinline block: suspend CoroutineScope.() -> T): T? {
    val r = withTimeoutPair(timeMillis, block)
    return if (r.second) r.first else null
}

/** The result and whether the block ended in time (the zero value and false otherwise): the one call of the inline [withTimeoutOrNull]. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.WithTimeoutPair(ctx, \$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.WithTimeoutPairUnit(ctx, \$0, \$1)")
public suspend fun <T> withTimeoutPair(timeMillis: Long, block: suspend CoroutineScope.() -> T): Pair<T, Boolean>

// ------------------------------------------------------------ the context in Go library calls (P-34, ADR-0029 section 4, Open decision 4a)

/**
 * The context of the calling coroutine as the Go `context.Context` that a Go function takes, so that a blocking Go call (HTTP, a database) is cancelled with
 * the coroutine: `http.newRequestWithContext(goContext(), "GET", url, null)`. The type [C] is the one the value goes to, the bound stub's `go.context.Context`;
 * it is the same Go value as [currentCoroutineContext], not a copy. Only the explicit call passes it, a Go function is never given the context by itself.
 */
@GoIntrinsic("ctx")
public suspend fun <C> goContext(): C

/** The Go `context.Context` of this context (the type is the one the value goes to, see [goContext]): `coroutineContext.asGo()`, `currentCoroutineContext().asGo()`. */
@GoIntrinsic("\$0")
public fun <C> CoroutineContext.asGo(): C

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.RunBlockingOn(\$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.RunBlockingOnUnit(\$0, \$1)")
public fun <T> runBlocking(context: CoroutineContext, block: suspend CoroutineScope.() -> T): T

public interface CancellableContinuation<in T> : kotlin.coroutines.Continuation<T> {
    @ExperimentalCoroutinesApi
    @GoIntrinsic("\$0.ResumeUndispatched(\$1, \$2)", statement = true)
    public fun CoroutineDispatcher.resumeUndispatched(value: T)
    @ExperimentalCoroutinesApi
    @GoIntrinsic("\$0.ResumeUndispatchedWithException(\$1, \$2)", statement = true)
    public fun CoroutineDispatcher.resumeUndispatchedWithException(exception: Throwable)

    @get:GoIntrinsic("\$0.IsActive()")
    public val isActive: Boolean
    @get:GoIntrinsic("\$0.IsCompleted()")
    public val isCompleted: Boolean
    @get:GoIntrinsic("\$0.IsCancelled()")
    public val isCancelled: Boolean

    @GoIntrinsic("\$0.Cancel(nil)")
    public fun cancel(): Boolean
    @GoIntrinsic("\$0.Cancel(\$1)")
    public fun cancel(cause: Throwable?): Boolean
    @GoIntrinsic("\$0.InvokeOnCancellation(\$1)", statement = true)
    public fun invokeOnCancellation(handler: (Throwable?) -> Unit)
    @GoIntrinsic("\$0.TryResume(\$1, \$2)")
    public fun tryResume(value:T,idempotent:Any?=null):Any?
    @GoIntrinsic("\$0.TryResumeWithException(\$1)")
    public fun tryResumeWithException(exception:Throwable):Any?
    @GoIntrinsic("\$0.CompleteResume(\$1)", statement=true)
    public fun completeResume(token:Any)
    @GoIntrinsic("\$0.Resume(\$1, \$2)", statement=true)
    public fun resume(value:T, onCancellation:((cause:Throwable)->Unit)?)
    @GoIntrinsic("\$0.ResumeResource(\$1, \$2)", statement=true)
    public fun <R:T> resume(value:R,onCancellation:((cause:Throwable,value:R,context:CoroutineContext)->Unit)?)
    @GoIntrinsic("\$0.TryResumeResource(\$1, \$2, \$3)")
    public fun <R:T> tryResume(value:R,idempotent:Any?,onCancellation:((cause:Throwable,value:R,context:CoroutineContext)->Unit)?):Any?
}

public suspend inline fun <T> suspendCancellableCoroutine(crossinline block: (CancellableContinuation<T>) -> Unit): T {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return nativeSuspendCancellableCoroutine<T> { c -> block(c) }
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SuspendCancellable[\$T0](ctx, \$0)")
internal suspend fun <T> nativeSuspendCancellableCoroutine(block: (CancellableContinuation<T>) -> Unit): T
