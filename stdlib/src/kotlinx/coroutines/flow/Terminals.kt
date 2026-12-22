@file:Suppress("NOTHING_TO_INLINE")

package kotlinx.coroutines.flow

import kotlin.collections.groupDestination
import kotlinx.coroutines.ExperimentalCoroutinesApi

// A successful match of a null element is distinct from no match.
public suspend inline fun <T> Flow<T>.any(crossinline predicate: suspend (T) -> Boolean): Boolean {
    var found = false
    collectWhile { item ->
        found = predicate(item)
        !found
    }
    return found
}

public suspend inline fun <T> Flow<T>.none(crossinline predicate: suspend (T) -> Boolean): Boolean =
    !any(predicate)

public suspend inline fun <T> Flow<T>.all(crossinline predicate: suspend (T) -> Boolean): Boolean =
    none { !predicate(it) }

/** Each collection owns its buffer. A full batch is handed off once.
 * Only normal upstream completion can flush the last partial batch. */
@ExperimentalCoroutinesApi
public inline fun <T> Flow<T>.chunked(size: Int): Flow<List<T>> {
    require(size > 0) { "Expected positive chunk size, but got $size" }
    return flow {
        var batch = mutableListOf<T>()
        this@chunked.collect { item ->
            batch.add(item)
            if (batch.size == size) {
                val full: List<T> = batch
                batch = mutableListOf<T>()
                emit(full)
            }
        }
        if (batch.isNotEmpty()) emit(batch)
    }
}

public suspend inline fun <T, K, V> Flow<T>.associate(
    crossinline transform: suspend (T) -> Pair<K, V>
): Map<K, V> = associateTo(mutableMapOf<K, V>(), transform)

public suspend inline fun <T, K, V, M : MutableMap<in K, in V>> Flow<T>.associateTo(
    destination: M, crossinline transform: suspend (T) -> Pair<K, V>
): M {
    collect { item ->
        val pair = transform(item)
        destination[pair.first] = pair.second
    }
    return destination
}

public suspend inline fun <T, K> Flow<T>.associateBy(
    crossinline keySelector: suspend (T) -> K
): Map<K, T> = associateByTo(mutableMapOf<K, T>(), keySelector)

public suspend inline fun <T, K, V> Flow<T>.associateBy(
    crossinline keySelector: suspend (T) -> K,
    crossinline valueTransform: suspend (T) -> V
): Map<K, V> = associateByTo(mutableMapOf<K, V>(), keySelector, valueTransform)

public suspend inline fun <T, K, M : MutableMap<in K, in T>> Flow<T>.associateByTo(
    destination: M, crossinline keySelector: suspend (T) -> K
): M = associateByTo(destination, keySelector) { it }

public suspend inline fun <T, K, V, M : MutableMap<in K, in V>> Flow<T>.associateByTo(
    destination: M, crossinline keySelector: suspend (T) -> K,
    crossinline valueTransform: suspend (T) -> V
): M {
    collect { item ->
        val key = keySelector(item)
        val value = valueTransform(item)
        destination[key] = value
    }
    return destination
}

public suspend inline fun <K, V> Flow<K>.associateWith(
    crossinline valueSelector: suspend (K) -> V
): Map<K, V> = associateWithTo(mutableMapOf<K, V>(), valueSelector)

public suspend inline fun <K, V, M : MutableMap<in K, in V>> Flow<K>.associateWithTo(
    destination: M, crossinline valueSelector: suspend (K) -> V
): M = associateByTo(destination, { it }, valueSelector)

public suspend inline fun <T, K> Flow<T>.groupBy(
    crossinline keySelector: suspend (T) -> K
): Map<K, List<T>> = groupByTo(mutableMapOf<K, MutableList<T>>(), keySelector)

public suspend inline fun <T, K, V> Flow<T>.groupBy(
    crossinline keySelector: suspend (T) -> K,
    crossinline valueTransform: suspend (T) -> V
): Map<K, List<V>> = groupByTo(mutableMapOf<K, MutableList<V>>(), keySelector, valueTransform)

public suspend inline fun <T, K, M : MutableMap<in K, MutableList<T>>> Flow<T>.groupByTo(
    destination: M, crossinline keySelector: suspend (T) -> K
): M = groupByTo(destination, keySelector) { it }

public suspend inline fun <T, K, V, M : MutableMap<in K, MutableList<V>>> Flow<T>.groupByTo(
    destination: M, crossinline keySelector: suspend (T) -> K,
    crossinline valueTransform: suspend (T) -> V
): M {
    collect { item ->
        val key = keySelector(item)
        val group = groupDestination<K, V>(destination, key)
        group.add(valueTransform(item))
    }
    return destination
}
