// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kotlin

import kotlin.reflect.KClass

/**
 * Expose a Kotlin failure as the final error result of a Go entry point.
 * A function returning Unit has just the error result. Kotlin callers
 * still receive the original throwable. [exceptionClasses] documents the
 * expected failures and does not filter what the wrapper catches.
 *
 * The mixed compiler supports ordinary and suspending top-level exports,
 * including generics, and non-overriding methods of final classes. A Go
 * caller supplies context.Context for a suspending entry. Private Kotlin
 * declarations can use this annotation without creating a Go wrapper.
 */
@Target(AnnotationTarget.FUNCTION)
public annotation class Throws(vararg val exceptionClasses: KClass<out Throwable>)
