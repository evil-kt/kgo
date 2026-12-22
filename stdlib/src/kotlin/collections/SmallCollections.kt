@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")

package kotlin.collections

import gokotlin.internal.GoIntrinsic

// Keep zero-argument overloads distinct from the vararg forms. The
// immutable empty instances are shared. Mutable factories allocate on
// every call, even when the requested collection starts empty.
public inline fun <T> listOf(): List<T> = emptyList()
public inline fun <T> setOf(): Set<T> = emptySet()
public inline fun <K, V> mapOf(): Map<K, V> = emptyMap()

public inline fun <T> arrayListOf(): ArrayList<T> = ArrayList()
public inline fun <T> mutableListOf(): MutableList<T> = ArrayList()
public inline fun <T> mutableSetOf(): MutableSet<T> = LinkedHashSet()
public inline fun <T> hashSetOf(): HashSet<T> = HashSet()
public inline fun <T> linkedSetOf(): LinkedHashSet<T> = LinkedHashSet()
public inline fun <K, V> mutableMapOf(): MutableMap<K, V> = LinkedHashMap()
public inline fun <K, V> hashMapOf(): HashMap<K, V> = HashMap()
public inline fun <K, V> linkedMapOf(): LinkedHashMap<K, V> = LinkedHashMap()

@GoIntrinsic("\$R{\$0}")
public fun <T> listOf(element: T): List<T>
@GoIntrinsic("\$R{\$0: {}}")
public fun <T> setOf(element: T): Set<T>
public inline fun <T : Any> listOfNotNull(element: T?): List<T> =
    if (element != null) listOf(element) else emptyList()
public inline fun <T : Any> setOfNotNull(element: T?): Set<T> =
    if (element != null) setOf(element) else emptySet()

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SealSingletonMap(\$0)")
internal fun <K, V> sealSingletonMap(source: MutableMap<K, V>): Map<K, V>

public inline fun <K, V> mapOf(pair: Pair<K, V>): Map<K, V> {
    val result = mutableMapOf<K,V>()
    result[pair.first] = pair.second
    return sealSingletonMap(result)
}
