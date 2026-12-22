// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT")

package kotlin

public abstract class Enum<E : Enum<E>>(name: String = "", ordinal: Int = 0) : Comparable<E> {
    public companion object {}
    public final val name: String
    public final val ordinal: Int
    public final override fun compareTo(other: E): Int
}
