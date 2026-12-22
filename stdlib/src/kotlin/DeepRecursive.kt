@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlin

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.coroutines.RestrictsSuspension

@GoRuntime("DeepRecursive")
public class DeepRecursiveFunction<T,R> private constructor()

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewDeepRecursive(\$0)",
    unitTarget="`github.com/evil-kt/kgo/rt`.NewDeepRecursiveUnit(\$0)")
@PublishedApi internal fun <R,T> newDeepRecursive(block: suspend DeepRecursiveScope<T,R>.(T)->R): DeepRecursiveFunction<T,R>

public inline fun <T,R> DeepRecursiveFunction(noinline block: suspend DeepRecursiveScope<T,R>.(T)->R): DeepRecursiveFunction<T,R> =
    newDeepRecursive<R,T>(block)

@GoIntrinsic("\$0.Invoke(\$1)")
public operator fun <T,R> DeepRecursiveFunction<T,R>.invoke(value:T):R

@RestrictsSuspension
@GoRuntime("DeepRecursive")
public sealed class DeepRecursiveScope<T,R> {
    @GoIntrinsic("\$0.Step(ctx,\$1)")
    public abstract suspend fun callRecursive(value:T): R
    @GoIntrinsic("\$1.Step(ctx,\$2)")
    public abstract suspend fun <U,S> DeepRecursiveFunction<U,S>.callRecursive(value:U):S
    @Deprecated("Use callRecursive to call another deep function",level=DeprecationLevel.ERROR)
    public operator fun DeepRecursiveFunction<*,*>.invoke(value:Any?):Nothing = error("Use callRecursive")
}
