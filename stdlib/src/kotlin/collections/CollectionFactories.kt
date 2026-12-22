// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY")

package kotlin.collections

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic

// Collection literals (S2-03): the elements are the literal of the Go type. `$R` is the Go type of the result, `$T0` of the first
// type argument. A `Pair` element `a to b` of a map literal is the entry `a: b` (no Pair exists at run time; Pair values are S2-08).

@GoIntrinsic("\$R{\$0}")
public fun <T> listOf(vararg elements: T): List<T>

@GoIntrinsic("\$R{}")
public fun <T> emptyList(): List<T>

@GoIntrinsic("&[]\$T0{\$0}")
public fun <T> mutableListOf(vararg elements: T): MutableList<T>

/** A mutable array-backed list in argument order. */
@GoIntrinsic("&[]\$T0{\$0}")
public fun <T> arrayListOf(vararg elements: T): ArrayList<T>

@GoIntrinsic("\$R{\$0: {}}")
public fun <T> setOf(vararg elements: T): Set<T>

@GoIntrinsic("\$R{}")
public fun <T> emptySet(): Set<T>

@GoIntrinsic("\$R{\$0: {}}")
public fun <T> mutableSetOf(vararg elements: T): MutableSet<T>

/** A mutable hash set containing the distinct input elements. */
@GoIntrinsic("\$R{\$0: {}}")
public fun <T> hashSetOf(vararg elements: T): HashSet<T>

@GoIntrinsic("\$R{\$0}")
public fun <K, V> mapOf(vararg pairs: Pair<K, V>): Map<K, V>

@GoIntrinsic("\$R{}")
public fun <K, V> emptyMap(): Map<K, V>

@GoIntrinsic("\$R{\$0}")
public fun <K, V> mutableMapOf(vararg pairs: Pair<K, V>): MutableMap<K, V>

/** The value of [key]; a missing key throws `NoSuchElementException` ("Key k is missing in the map.") as in Kotlin (P-10, Q63). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.GetValue(\$0, \$1)")
public fun <K, V> Map<K, V>.getValue(key: K): V

/** `List(size) { index -> element }` (P-123, Q479): the function of the same name as the interface, as in Kotlin. */
public inline fun <T> List(size: Int, init: (Int) -> T): List<T> {
    val result = mutableListOf<T>()
    result.ensureCapacity(size)
    for (i in 0 until size) {
        result.add(init(i))
    }
    return result
}

/** `MutableList(size) { index -> element }` (P-123). */
public inline fun <T> MutableList(size: Int, init: (Int) -> T): MutableList<T> {
    val result = mutableListOf<T>()
    result.ensureCapacity(size)
    for (i in 0 until size) {
        result.add(init(i))
    }
    return result
}

public inline fun <E> buildList(builderAction: MutableList<E>.() -> Unit): List<E> {
    contract { callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE) }
    val list = startBuilding(mutableListOf<E>())
    list.builderAction()
    return finishBuilding(list)
}

public inline fun <K, V> buildMap(builderAction: MutableMap<K, V>.() -> Unit): Map<K, V> {
    contract { callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE) }
    val map = startBuilding(mutableMapOf<K, V>())
    map.builderAction()
    return finishBuilding(map)
}
