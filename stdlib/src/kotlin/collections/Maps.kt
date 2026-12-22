@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.collections

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic

@GoIntrinsic("\$0.WithDefault(\$1)")
public fun <K,V> Map<K,V>.withDefault(defaultValue: (K) -> V): Map<K,V>
@GoIntrinsic("\$0.WithDefault(\$1)")
public fun <K,V> MutableMap<K,V>.withDefault(defaultValue: (K) -> V): MutableMap<K,V>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapContainsValue(\$0, \$1, false)")
public fun <K,@kotlin.internal.OnlyInputTypes V> Map<K,V>.containsValue(value: V): Boolean
public inline fun <M,R> M.ifEmpty(defaultValue: () -> R): R where M : Map<*,*>, M : R {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return if (isEmpty()) defaultValue() else this
}

// Keep the calls visible to loop lowering. It can then turn destructuring
// into a direct range over the keys and values without creating an entry.
@GoIntrinsic("\$0.Key")
public operator fun <K, V> Map.Entry<K, V>.component1(): K
@GoIntrinsic("\$0.Value")
public operator fun <K, V> Map.Entry<K, V>.component2(): V
public inline fun <K,V> Map.Entry<K,V>.toPair(): Pair<K,V> = key to value
@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IsDetachedEntry(\$0)")
internal fun isDetachedEntry(entry: Any): Boolean

public inline fun <K,V> Map.Entry<K,V>.copy(): Map.Entry<K,V> =
    if (isDetachedEntry(this)) this else mapEntry(key, value)

public inline fun <K,V> Map<K,V>.getOrElse(key:K, defaultValue:() -> V): V {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return this[key] ?: defaultValue()
}
public inline fun <K,V> Map<K,V>.getOrElseIfNull(key:K, defaultValue:() -> V): V {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return this[key] ?: defaultValue()
}
public inline fun <K,V> Map<K,V>.getOrElseIfMissing(key:K, defaultValue:() -> V): V {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return if (containsKey(key)) getValue(key) else defaultValue()
}

public inline fun <K,V> MutableMap<K,V>.getOrPutIfNull(key:K, defaultValue:() -> V): V {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return getOrPut(key, defaultValue)
}

public inline fun <K,V> MutableMap<K,V>.getOrPutIfMissing(key:K, defaultValue:() -> V): V {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    if (containsKey(key)) return getValue(key)
    val v = defaultValue()
    this[key] = v
    return v
}
public inline fun <K,V> MutableMap<K,V>.remove(key: K, value: V): Boolean {
    if (!containsKey(key) || getValue(key) != value) return false
    remove(key)
    return true
}
public inline fun <K,V> MutableMap<K,V>.putAll(from: Map<out K,V>) {
    for ((key,v) in from) this[key] = v
}
public inline fun <K,V,M:MutableMap<in K,in V>> Map<out K,V>.toMap(destination: M): M {
    destination.putAll(this)
    return destination
}
public inline operator fun <K,V> MutableMap<in K,in V>.plusAssign(pair: Pair<K,V>) {
    this[pair.first] = pair.second
}
public inline operator fun <K,V> MutableMap<in K,in V>.plusAssign(map: Map<out K,V>) { putAll(map) }
public inline operator fun <K,V> MutableMap<K,V>.minusAssign(key: K) { remove(key) }

public inline fun <K,V,R,M:MutableMap<in R,in V>> Map<out K,V>.mapKeysTo(destination: M, transform: (Map.Entry<K,V>) -> R): M {
    for ((k,v) in this) destination[transform(mapEntry(k,v))] = v
    return destination
}
public inline fun <K,V,R,M:MutableMap<in K,in R>> Map<out K,V>.mapValuesTo(destination: M, transform: (Map.Entry<K,V>) -> R): M {
    for ((k,v) in this) destination[k] = transform(mapEntry(k,v))
    return destination
}
public inline fun <K,V,M:MutableMap<in K,in V>> Map<out K,V>.filterTo(destination: M, predicate: (Map.Entry<K,V>) -> Boolean): M {
    for ((k,v) in this) if (predicate(mapEntry(k,v))) destination[k] = v
    return destination
}
public inline fun <K,V,M:MutableMap<in K,in V>> Map<out K,V>.filterNotTo(destination: M, predicate: (Map.Entry<K,V>) -> Boolean): M =
    filterTo(destination) { !predicate(it) }
public inline fun <K,V> Map<out K,V>.asIterable(): Iterable<Map.Entry<K,V>> = entries
public inline fun <K,V> Map<out K,V>.any(): Boolean = !isEmpty()
public inline fun <K,V> Map<out K,V>.none(): Boolean = isEmpty()
public inline fun <K,V> Map<out K,V>.count(): Int = size
public inline fun <K,V,M:Map<K,V>> M.onEach(action: (Map.Entry<K,V>) -> Unit): M {
    val map:Map<K,V> = this
    for ((k,v) in map) action(mapEntry(k,v))
    return this
}
public inline fun <K,V,M:Map<K,V>> M.onEachIndexed(action: (Int,Map.Entry<K,V>) -> Unit): M {
    var index = 0
    val map:Map<K,V> = this
    for ((k,v) in map) action(index++,mapEntry(k,v))
    return this
}
public inline fun <K,V,R:Any> Map<out K,V>.firstNotNullOfOrNull(transform:(Map.Entry<K,V>)->R?): R? {
    for ((k,v) in this) {
        val r = transform(mapEntry(k,v))
        if (r != null) return r
    }
    return null
}
public inline fun <K,V,R:Any> Map<out K,V>.firstNotNullOf(transform:(Map.Entry<K,V>)->R?): R =
    firstNotNullOfOrNull(transform) ?: throw NoSuchElementException()
