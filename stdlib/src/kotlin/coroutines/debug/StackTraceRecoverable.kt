@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY")

package kotlin.coroutines.debug

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.coroutines.ExperimentalStdlibCoroutineSupportApi

/** Opt-in contract for exceptions that can produce a copy with a recovery cause. */
@ExperimentalStdlibCoroutineSupportApi
@GoRuntime("StackTraceRecoverable", pointer = false)
public interface StackTraceRecoverable<T> where T : Throwable, T : StackTraceRecoverable<T> {
    @GoIntrinsic("\$0.CopyForStackTraceRecovery()")
    public fun copyForStackTraceRecovery(): T?
}
