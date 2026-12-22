// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlin.collections

import gokotlin.internal.GoIntrinsic

// The source backend exposes Go maps directly. The joint compiler uses
// the concrete declarations in stdlib/kgo/kotlin/collections instead.
public typealias LinkedHashSet<E> = MutableSet<E>
public typealias HashMap<K, V> = MutableMap<K, V>
public typealias LinkedHashMap<K, V> = MutableMap<K, V>
public typealias HashSet<E> = MutableSet<E>

@GoIntrinsic("\$R{}")
public fun <E> HashSet(): MutableSet<E>

public inline fun <E> HashSet(elements: Collection<E>): MutableSet<E> {
    val result = mutableSetOf<E>()
    for (x in elements) {
        result.add(x)
    }
    return result
}

@GoIntrinsic("\$R{}")
public fun <K, V> HashMap(): MutableMap<K, V>

@GoIntrinsic("\$R{}")
public fun <K, V> LinkedHashMap(): MutableMap<K, V>

/** A new map of the entries of [original] (P-335, MK-16): `maps.Clone`, a shallow copy; the Go map walk order is random (Q197), as for the original. */
@GoIntrinsic("maps.Clone(\$0)")
public fun <K, V> HashMap(original: Map<K, V>): MutableMap<K, V>

/** The same as `HashMap(original)`: [LinkedHashMap] is the plain Go map (Q197). */
@GoIntrinsic("maps.Clone(\$0)")
public fun <K, V> LinkedHashMap(original: Map<K, V>): MutableMap<K, V>

public inline fun <E> LinkedHashSet():LinkedHashSet<E> = HashSet()
public inline fun <E> LinkedHashSet(elements:Collection<E>):LinkedHashSet<E> = elements.toMutableSet()
public inline fun <K, V> HashMap(initialCapacity: Int): HashMap<K, V> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    return mutableMapOf()
}

public inline fun <K, V> HashMap(initialCapacity: Int, loadFactor: Float): HashMap<K, V> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    require(loadFactor > 0f) { "Illegal load factor: $loadFactor" }
    return mutableMapOf()
}

public inline fun <K, V> LinkedHashMap(initialCapacity: Int): LinkedHashMap<K, V> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    return mutableMapOf()
}

public inline fun <K, V> LinkedHashMap(initialCapacity: Int, loadFactor: Float): LinkedHashMap<K, V> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    require(loadFactor > 0f) { "Illegal load factor: $loadFactor" }
    return mutableMapOf()
}

public inline fun <E> HashSet(initialCapacity: Int): HashSet<E> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    return mutableSetOf()
}

public inline fun <E> HashSet(initialCapacity: Int, loadFactor: Float): HashSet<E> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    require(loadFactor > 0f) { "Illegal load factor: $loadFactor" }
    return mutableSetOf()
}

public inline fun <E> LinkedHashSet(initialCapacity: Int): LinkedHashSet<E> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    return mutableSetOf()
}

public inline fun <E> LinkedHashSet(initialCapacity: Int, loadFactor: Float): LinkedHashSet<E> {
    require(initialCapacity >= 0) { "Illegal initial capacity: $initialCapacity" }
    require(loadFactor > 0f) { "Illegal load factor: $loadFactor" }
    return mutableSetOf()
}
