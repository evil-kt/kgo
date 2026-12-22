// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlin

import kotlin.contracts.*

/**
 * `AutoCloseable` and `Closeable` (S4-04): interfaces that a class of the program implements, and [use], written as Kotlin's own: the body
 * runs in a try, the resource is closed in the finally, and a close failure after a failed body is added to the body's exception as suppressed.
 * A Go `io.Closer` is not adapted here (S5-04, the bindings).
 */

public interface AutoCloseable {
    public fun close()
}

public interface Closeable : AutoCloseable {
    override fun close()
}

/** Calls [block] with this resource and closes the resource afterwards, also when [block] throws; the result of [block] is returned. */
public inline fun <T : AutoCloseable?, R> T.use(block: (T) -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    var primary: Throwable? = null
    try {
        return block(this)
    } catch (e: Throwable) {
        primary = e
        throw e
    } finally {
        if (this != null) {
            if (primary == null) {
                this.close()
            } else {
                try {
                    this.close()
                } catch (closeException: Throwable) {
                    primary.addSuppressed(closeException)
                }
            }
        }
    }
}


@gokotlin.internal.GoIntrinsic("`github.com/evil-kt/kgo/rt`.CloseAction(\$0)")
public fun AutoCloseable(closeAction:()->Unit): AutoCloseable
