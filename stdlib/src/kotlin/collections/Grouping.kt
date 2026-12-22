@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("Grouping")
public interface Grouping<T, out K> {
    @GoIntrinsic("\$0.SourceIterator()")
    public fun sourceIterator(): Iterator<T>
    @GoIntrinsic("\$0.KeyOf(\$1)")
    public fun keyOf(element: T): K
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewGrouping(\$0,\$1)")
internal fun <T,K> grouping(source: () -> Iterator<T>, keySelector: (T) -> K): Grouping<T,K>

public inline fun <T,K> Iterable<T>.groupingBy(noinline keySelector: (T) -> K): Grouping<T,K> =
    grouping({ iterator() }, keySelector)

public inline fun <T,K> Array<out T>.groupingBy(noinline keySelector: (T) -> K): Grouping<T,K> =
    grouping({ iterator() }, keySelector)

public inline fun <T,K,R,M:MutableMap<in K,R>> Grouping<T,K>.aggregateTo(
    destination: M,
    operation: (key: K, accumulator: R?, element: T, first: Boolean) -> R
): M {
    val source = sourceIterator()
    while (source.hasNext()) {
        val item = source.next()
        val key = keyOf(item)
        val previous = destination[key]
        destination[key] = operation(key, previous, item, previous == null && !destination.containsKey(key))
    }
    return destination
}

public inline fun <T,K,R> Grouping<T,K>.aggregate(
    operation: (key: K, accumulator: R?, element: T, first: Boolean) -> R
): Map<K,R> = aggregateTo(mutableMapOf<K,R>(), operation)

public inline fun <T,K,R,M:MutableMap<in K,R>> Grouping<T,K>.foldTo(
    destination: M,
    initialValueSelector: (key: K, element: T) -> R,
    operation: (key: K, accumulator: R, element: T) -> R
): M {
    val source = sourceIterator()
    while (source.hasNext()) {
        val item = source.next()
        val key = keyOf(item)
        val previous = if (destination.containsKey(key)) destination.getValue(key) else initialValueSelector(key, item)
        destination[key] = operation(key, previous, item)
    }
    return destination
}

public inline fun <T,K,R> Grouping<T,K>.fold(
    initialValueSelector: (key: K, element: T) -> R,
    operation: (key: K, accumulator: R, element: T) -> R
): Map<K,R> = foldTo(mutableMapOf<K,R>(),initialValueSelector,operation)

public inline fun <T,K,R,M:MutableMap<in K,R>> Grouping<T,K>.foldTo(
    destination: M, initialValue: R, operation: (accumulator: R, element: T) -> R
): M = foldTo(destination, { _,_ -> initialValue }, { _,acc,v -> operation(acc,v) })

public inline fun <T,K,R> Grouping<T,K>.fold(initialValue: R, operation: (R,T) -> R): Map<K,R> =
    foldTo(mutableMapOf<K,R>(), initialValue, operation)

public inline fun <S,T:S,K,M:MutableMap<in K,S>> Grouping<T,K>.reduceTo(
    destination: M, operation: (key:K, accumulator:S, element:T) -> S
): M {
    val source = sourceIterator()
    while (source.hasNext()) {
        val item = source.next()
        val key = keyOf(item)
        destination[key] = if (destination.containsKey(key)) operation(key, destination.getValue(key), item) else item
    }
    return destination
}

public inline fun <S,T:S,K> Grouping<T,K>.reduce(operation: (K,S,T) -> S): Map<K,S> =
    reduceTo(mutableMapOf<K,S>(),operation)

public inline fun <T,K,M:MutableMap<in K,Int>> Grouping<T,K>.eachCountTo(destination: M): M =
    foldTo(destination, 0) { acc,_ -> acc + 1 }

public inline fun <T,K> Grouping<T,K>.eachCount(): Map<K,Int> = eachCountTo(mutableMapOf<K,Int>())

// Keep the selector's concrete key type when the destination accepts a
// supertype. Inlining getOrPut on a captured "in K" would widen the key.
@PublishedApi
internal inline fun <K,V> groupDestination(
    target:MutableMap<in K,MutableList<V>>, key:K
): MutableList<V> {
    val existing=target[key]
    if (existing!=null) return existing
    val list=mutableListOf<V>()
    target[key]=list
    return list
}
