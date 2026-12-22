@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)
package kotlinx.coroutines.testing

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.coroutines.*
import kotlin.concurrent.atomics.*
import kotlin.test.*
import kotlin.time.*

typealias TestResult = Unit
const val VERBOSE = false
const val isStressTest = false
const val stressTestMultiplier = 1
const val stressTestMultiplierSqrt = 1
const val isJavaAndWindows = false
const val isNative = false
const val isBoundByJsTestTimeout = false
// Go and JVM each use a local runBlocking event loop.
const val usesSharedEventLoop = false

// Each case owns its own diagnostics and order counter. Record the first
// harness failure even if the coroutine under test catches the exception.
open class TestBase {
    private val step = AtomicInt(0)
    private val problem = AtomicReference<Throwable?>(null)
    fun reportError(error: Throwable) { problem.compareAndSet(null, error) }
    fun hasError(): Boolean = problem.load() != null
    private fun abort(message: String): Nothing {
        val cause = AssertionError(message)
        reportError(cause)
        throw cause
    }
    fun expect(index: Int) {
        val actual = step.incrementAndFetch()
        if (actual != index) abort("expected step $index, reached $actual")
    }
    fun finish(index: Int) {
        val actual = step.exchange(Int.MIN_VALUE) + 1
        if (actual != index) abort("expected final step $index, reached $actual")
    }
    fun expectUnreached() { abort("unreachable code after step " + step.load()) }
    fun checkFinishCall(allowNotUsingExpect: Boolean = true) {
        val failure = problem.load()
        if (failure != null) throw failure
        val seen = step.load()
        if (seen > 0 || (seen == 0 && !allowNotUsingExpect)) abort("missing finish after step $seen")
    }
    fun reset() { checkFinishCall(); step.store(0) }
    fun checkFinished() { checkFinishCall() }

    fun runTest(
        expected: ((Throwable) -> Boolean)? = null,
        unhandled: List<(Throwable) -> Boolean> = emptyList(),
        block: suspend CoroutineScope.() -> Unit
    ): TestResult {
        val count = AtomicInt(0)
        val handler = CoroutineExceptionHandler { _, error ->
            if (error !is CancellationException) {
                val item = count.fetchAndIncrement()
                if (item >= unhandled.size || !unhandled[item](error)) reportError(error)
            }
        }
        var caught: Throwable? = null
        try {
            runBlocking(context = handler, block = block)
        } catch (cause: Throwable) {
            caught = cause
            if (expected == null || !expected(cause)) throw cause
        }
        if (caught == null && expected != null) abort("missing expected exception")
        if (count.load() != unhandled.size) abort("unexpected number of unhandled errors " + count.load())
        val failure = problem.load()
        if (failure != null) throw failure
    }
    protected suspend fun currentDispatcher(): ContinuationInterceptor = coroutineContext[ContinuationInterceptor]!!
}

fun TestBase.error(message: Any, cause: Throwable? = null): Nothing {
    val failure = IllegalStateException(message.toString(), cause)
    reportError(failure)
    throw failure
}
fun <T> T.void() {}
suspend inline fun hang(onCancellation: () -> Unit) {
    try { suspendCancellableCoroutine<Unit> { } } finally { onCancellation() }
}
suspend inline fun <reified T : Throwable> assertFailsWith(flow: Flow<*>) =
    kotlin.test.assertFailsWith<T> { flow.collect() }
suspend fun Flow<Int>.sum(): Int = fold(0) { sum, item -> sum + item }
suspend fun Flow<Long>.longSum(): Long = fold(0L) { sum, item -> sum + item }
inline fun <T> assertRunsFast(timeout: Duration, block: () -> T): T {
    val start = TimeSource.Monotonic.markNow()
    val result = block()
    check(start.elapsedNow() < timeout)
    return result
}
inline fun <T> assertRunsFast(block: () -> T): T = assertRunsFast(2.toDuration(DurationUnit.SECONDS), block)
class TestException(message: String? = null, private val data: Any? = null) : Throwable(message)
class TestException1(message: String? = null, private val data: Any? = null) : Throwable(message)
class TestException2(message: String? = null, private val data: Any? = null) : Throwable(message)
class TestException3(message: String? = null, private val data: Any? = null) : Throwable(message)
class TestCancellationException(message: String? = null, private val data: Any? = null) : CancellationException(message)
class TestRuntimeException(message: String? = null, private val data: Any? = null) : RuntimeException(message)
class RecoverableTestException(message: String? = null) : RuntimeException(message)
class RecoverableTestCancellationException(message: String? = null) : CancellationException(message)
class BadClass {
    override fun toString(): String = error("toString")
    override fun equals(other: Any?): Boolean = error("equals")
    override fun hashCode(): Int = error("hashCode")
}

fun wrapperDispatcher(context: CoroutineContext): CoroutineContext {
    val base = context[ContinuationInterceptor] as CoroutineDispatcher
    return object : CoroutineDispatcher() {
        override fun isDispatchNeeded(context: CoroutineContext): Boolean = base.isDispatchNeeded(context)
        override fun dispatch(context: CoroutineContext, block: Runnable) { base.dispatch(context, block) }
    }
}
suspend fun wrapperDispatcher(): CoroutineContext = wrapperDispatcher(coroutineContext)
