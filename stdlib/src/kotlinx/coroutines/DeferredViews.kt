@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlinx.coroutines

import gokotlin.internal.GoIntrinsic

@ExperimentalCoroutinesApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReadOnlyDeferred[\$T0](\$0)")
public fun <T> CompletableDeferred<T>.asDeferred(): Deferred<T>
