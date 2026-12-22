@file:Suppress("NOTHING_TO_INLINE")
package kotlinx.coroutines.channels

public suspend inline fun <E, C : MutableCollection<E>> ReceiveChannel<E>.consumeTo(collection: C): C {
    consumeEach { item -> collection.add(item) }
    return collection
}
