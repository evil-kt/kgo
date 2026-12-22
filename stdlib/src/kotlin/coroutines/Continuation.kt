@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin.coroutines

import gokotlin.internal.GoIntrinsic
import kotlin.contracts.*

public interface CoroutineContext {
    public interface Key<E : Element>
    public interface Element : CoroutineContext {
        @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextKeyOf(\$0)")
        public val key: Key<*>
        @Suppress("UNCHECKED_CAST")
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextGet[\$T0](\$0, \$1)")
        override operator fun <E: Element> get(key:Key<E>):E? = if (this.key == key) this as E else null
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextFold(\$0, \$1, \$2)")
        override fun <R> fold(initial:R, operation:(R,Element)->R):R = operation(initial,this)
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextPlus(\$0, \$1)")
        override operator fun plus(context: CoroutineContext): CoroutineContext = combineContexts(this,context)
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextMinus(\$0, \$1)")
        override fun minusKey(key:Key<*>):CoroutineContext = if (this.key == key) EmptyCoroutineContext else this
    }
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextGet[\$T0](\$0, \$1)")
    public operator fun <E : Element> get(key: Key<E>): E?
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextFold(\$0, \$1, \$2)")
    public fun <R> fold(initial: R, operation: (R, Element) -> R): R
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextPlus(\$0, \$1)")
    public operator fun plus(context: CoroutineContext): CoroutineContext
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextMinus(\$0, \$1)")
    public fun minusKey(key: Key<*>): CoroutineContext
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextPlus(\$0, \$1)")
internal fun combineContexts(a:CoroutineContext,b:CoroutineContext):CoroutineContext

public abstract class AbstractCoroutineContextElement(
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextKeyOf(\$0)")
    public override val key:CoroutineContext.Key<*>
) : CoroutineContext.Element

@RequiresOptIn(level=RequiresOptIn.Level.WARNING)
public annotation class ExperimentalStdlibCoroutineSupportApi

public interface ContinuationInterceptor : CoroutineContext.Element {
    public companion object Key : CoroutineContext.Key<ContinuationInterceptor>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.PolymorphicElement[\$T0](\$0, \$1)")
    override operator fun <E : CoroutineContext.Element> get(key: CoroutineContext.Key<E>): E? =
        getPolymorphicElement(key)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.MinusPolymorphicKey(\$0, \$1)")
    override fun minusKey(key: CoroutineContext.Key<*>): CoroutineContext = minusPolymorphicKey(key)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.InterceptContinuation(\$0, \$1)")
    public fun <T> interceptContinuation(continuation: Continuation<T>): Continuation<T>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReleaseContinuation(\$0, \$1)", statement=true)
    public fun releaseInterceptedContinuation(continuation: Continuation<*>) {}
}
public object EmptyCoroutineContext : CoroutineContext {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextGet[\$T0](\$0, \$1)")
    override operator fun <E : CoroutineContext.Element> get(key: CoroutineContext.Key<E>): E? = null
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextFold(\$0, \$1, \$2)")
    override fun <R> fold(initial: R, operation: (R, CoroutineContext.Element) -> R): R = initial
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextPlus(\$0, \$1)")
    override operator fun plus(context: CoroutineContext): CoroutineContext = context
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextMinus(\$0, \$1)")
    override fun minusKey(key: CoroutineContext.Key<*>): CoroutineContext = this
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.HashCode(\$0)")
    override fun hashCode(): Int = 0
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
    override fun toString(): String = "EmptyCoroutineContext"
}

public interface Continuation<in T> {
    @get:GoIntrinsic("\$0.Context()")
    public val context: CoroutineContext

    @GoIntrinsic("\$0.ResumeWith(\$1)", statement = true)
    public fun resumeWith(result: Result<T>)
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewContinuation[\$T0](\$0, \$1)")
public fun <T> Continuation(context: CoroutineContext, resumeWith: (Result<T>) -> Unit): Continuation<T>

public inline fun <T> Continuation<T>.resume(value: T) {
    resumeWith(Result.success(value))
}

public inline fun <T> Continuation<T>.resumeWithException(exception: Throwable) {
    resumeWith(Result.failure<T>(exception))
}

public suspend inline fun <T> suspendCoroutine(crossinline block: (Continuation<T>) -> Unit): T {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return nativeSuspendCoroutine<T> { c -> block(c) }
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SuspendCoroutine[\$T0](ctx, \$0)")
internal suspend fun <T> nativeSuspendCoroutine(block: (Continuation<T>) -> Unit): T

@get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.CurrentContext(ctx)")
public val coroutineContext: CoroutineContext
    get() = throw NotImplementedError("intrinsic")

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.StartCoroutine(\$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.StartCoroutineUnit(\$0, \$1)")
public fun <T> (suspend () -> T).startCoroutine(completion: Continuation<T>): Unit

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CreateCoroutine(\$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.CreateCoroutineUnit(\$0, \$1)")
public fun <T> (suspend () -> T).createCoroutine(completion: Continuation<T>): Continuation<Unit>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.StartCoroutineOn(\$0, \$1, \$2)", unitTarget = "`github.com/evil-kt/kgo/rt`.StartCoroutineOnUnit(\$0, \$1, \$2)")
public fun <R, T> (suspend R.() -> T).startCoroutine(receiver: R, completion: Continuation<T>): Unit

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CreateCoroutineOn(\$0, \$1, \$2)", unitTarget = "`github.com/evil-kt/kgo/rt`.CreateCoroutineOnUnit(\$0, \$1, \$2)")
public fun <R, T> (suspend R.() -> T).createCoroutine(receiver: R, completion: Continuation<T>): Continuation<Unit>

@Target(AnnotationTarget.CLASS)
public annotation class RestrictsSuspension
