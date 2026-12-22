// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY")

package kotlin

/**
 * Orders two values (P-114, Q468, P-129): negative when the first comes first, zero when they are equal, positive when the second comes first.
 * A `fun interface`: `Comparator<String> { a, b -> ... }` and a plain lambda `{ a, b -> ... }` both work where one is expected, and a class or a
 * `companion object` can implement it (`companion object : Comparator<Item> { override fun compare(a: Item, b: Item) = ... }`).
 */
public fun interface Comparator<in T> {
    public fun compare(a: T, b: T): Int
}
