@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin.coroutines.intrinsics

import gokotlin.internal.GoIntrinsic
import kotlin.coroutines.Continuation

@get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.CoroutineSuspended")
public val COROUTINE_SUSPENDED: Any
    get() = throw NotImplementedError("intrinsic")

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SuspendUnintercepted[\$T0](ctx, \$0)")
public suspend fun <T> suspendCoroutineUninterceptedOrReturn(block: (Continuation<T>) -> Any?): T

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Intercepted(\$0)")
public fun <T> Continuation<T>.intercepted(): Continuation<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.StartUnintercepted(\$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.StartUninterceptedUnit(\$0, \$1)")
public fun <T> (suspend () -> T).startCoroutineUninterceptedOrReturn(completion: Continuation<T>): Any?

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.StartUninterceptedOn(\$0, \$1, \$2)", unitTarget = "`github.com/evil-kt/kgo/rt`.StartUninterceptedOnUnit(\$0, \$1, \$2)")
public fun <R,T> (suspend R.() -> T).startCoroutineUninterceptedOrReturn(receiver: R, completion: Continuation<T>): Any?

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CreateUnintercepted(\$0, \$1)", unitTarget = "`github.com/evil-kt/kgo/rt`.CreateUninterceptedUnit(\$0, \$1)")
public fun <T> (suspend () -> T).createCoroutineUnintercepted(completion: Continuation<T>): Continuation<Unit>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CreateUninterceptedOn(\$0, \$1, \$2)", unitTarget = "`github.com/evil-kt/kgo/rt`.CreateUninterceptedOnUnit(\$0, \$1, \$2)")
public fun <R,T> (suspend R.() -> T).createCoroutineUnintercepted(receiver: R, completion: Continuation<T>): Continuation<Unit>
