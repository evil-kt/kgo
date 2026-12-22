@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlinx.coroutines.internal

import gokotlin.internal.GoIntrinsic
import kotlin.coroutines.Continuation

// Low-level coroutine builders call these before running an unintercepted
// block. A Go execution trace can observe the calls without wrapping the
// continuation or changing its dispatcher.
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProbeCoroutineCreated[\$T0](\$0)")
internal fun <T> probeCoroutineCreated(completion: Continuation<T>): Continuation<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProbeCoroutineResumed[\$T0](\$0)", statement = true)
internal fun <T> probeCoroutineResumed(completion: Continuation<T>)
