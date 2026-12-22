// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlin.collections

import gokotlin.internal.GoIntrinsic

// The source backend represents an ArrayList as its mutable slice type.
public typealias ArrayList<E> = MutableList<E>

@GoIntrinsic("&[]\$T0{}")
public fun <E> ArrayList(): MutableList<E>

/** The capacity is a hint: the list is empty, with room for [initialCapacity] elements. */
public inline fun <E> ArrayList(initialCapacity: Int): MutableList<E> {
    val result = mutableListOf<E>()
    result.ensureCapacity(initialCapacity)
    return result
}

/** A new list of the elements, in order: a copy of the slice as `toMutableList()` (P-197). */
@GoIntrinsic("&append([]\$T0{}, \$0...)")
public fun <E> ArrayList(elements: Collection<E>): MutableList<E>

/** A new list of the elements of a set (a Go map, so in the random order of a Go map walk, Q197). */
public inline fun <E> ArrayList(elements: Set<E>): MutableList<E> {
    val result = mutableListOf<E>()
    result.ensureCapacity(elements.size)
    for (x in elements) {
        result.add(x)
    }
    return result
}
