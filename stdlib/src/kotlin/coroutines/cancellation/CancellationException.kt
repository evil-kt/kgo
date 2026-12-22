// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")

package kotlin.coroutines.cancellation

import gokotlin.internal.GoIntrinsic

/** Cancellation is an ordinary catchable exception. The task tree uses
 * its type to distinguish cancellation from a failing child. */
public open class CancellationException : IllegalStateException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCancellationException(nil, nil)")
    public constructor() : super()

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCancellationException(\$0, nil)")
    public constructor(message: String?) : super(message)
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCancellationException(\$0, \$1)")
public fun CancellationException(message: String?, cause: Throwable?): CancellationException

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCancellationExceptionCause(\$0)")
public fun CancellationException(cause: Throwable?): CancellationException
