// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin

import gokotlin.internal.GoIntrinsic

/**
 * `val x by lazy { ... }` (S3-16): the Go `*rt.Lazy[T]` of rt/lazy.go. Its value is read through `Get`, which runs the initialiser on the first
 * read and keeps the result (the mutex of rt makes the first read safe for concurrent readers, as Kotlin's default mode does).
 */
public interface Lazy<out T> {
    @get:GoIntrinsic("\$0.Get()")
    val value: T
    @GoIntrinsic("\$0.IsInitialized()")
    public fun isInitialized():Boolean
    @GoIntrinsic("\$0.String()")
    override fun toString():String
}

/**
 * The modes of `lazy(mode, initializer)` (S3-28): a Go named int in rt/lazy.go (`rt.LazyThreadSafetyMode`, the entries `rt.LazyThreadSafetyModeNone`
 * ...), not generated code. The ordinals are Kotlin's.
 */
public enum class LazyThreadSafetyMode { SYNCHRONIZED, PUBLICATION, NONE }

/** `lazy(initializer)`: a Lazy whose value is the result of [initializer], computed by the first read. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewLazy(\$0)")
public fun <T> lazy(initializer: () -> T): Lazy<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewLazyMode[\$T0](\$0,\$1)")
public fun <T> lazy(mode: LazyThreadSafetyMode, initializer: () -> T): Lazy<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.LazyOf[\$T0](\$0)")
public fun <T> lazyOf(value:T): Lazy<T>

@Deprecated("Synchronization on Any? is only supported on the JVM.",level=DeprecationLevel.ERROR)
public inline fun <T> lazy(lock:Any?,noinline initializer:()->T):Lazy<T> = lazy(initializer)

/** The unlocked Lazy of `lazy(NONE, init)`: the one call of the inline `lazy` above (rt.NewLazyUnsynchronized, S3-24). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewLazyUnsynchronized(\$0)")
public fun <T> lazyUnsynchronized(initializer: () -> T): Lazy<T>

/**
 * The delegate operator of `val x by lazy`: `x` reads the Lazy's value. The codegen never calls it: DelegationLowering reads the value directly
 * (the property reference argument `property` has no Go form).
 */
public operator fun <T> Lazy<T>.getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = value
