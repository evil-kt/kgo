// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kotlin.collections

// Iterable may also refer to a Collection whose size is known without
// traversal. On a plain iterator, availability and retrieval are separate
// operations: any() and none() must not consume an item.

public inline fun <T> Iterable<T>.sumOf(selector: (T) -> Int): Int {
    var total = 0
    for (element in this) {
        total += selector(element)
    }
    return total
}

@OverloadResolutionByLambdaReturnType
public inline fun <T> Iterable<T>.sumOf(selector: (T) -> Long): Long {
    var total = 0L
    for (element in this) {
        total += selector(element)
    }
    return total
}

@OverloadResolutionByLambdaReturnType
public inline fun <T> Iterable<T>.sumOf(selector: (T) -> Double): Double {
    var total = 0.0
    for (element in this) {
        total += selector(element)
    }
    return total
}

public inline fun <T> Iterable<T>.count(): Int {
    if (this is Collection<*>) return size
    var total = 0
    for (element in this) {
        total += 1
        if (total < 0) throw ArithmeticException("Count overflow has happened.")
    }
    return total
}

public inline fun <T> Iterable<T>.count(predicate: (T) -> Boolean): Int {
    if (this is Collection<*> && isEmpty()) return 0
    var total = 0
    for (element in this) {
        if (predicate(element)) {
            total += 1
            if (total < 0) throw ArithmeticException("Count overflow has happened.")
        }
    }
    return total
}

// The early exits are a `break` out of the loop, as in the `List` overloads (Aggregates.kt): a `return` from inside the loop would need a wrapper loop in Go.

public inline fun <T> Iterable<T>.any(): Boolean =
    if (this is Collection<*>) !isEmpty() else iterator().hasNext()

public inline fun <T> Iterable<T>.any(predicate: (T) -> Boolean): Boolean {
    if (this is Collection<*> && isEmpty()) return false
    var found = false
    for (element in this) {
        if (predicate(element)) {
            found = true
            break
        }
    }
    return found
}

public inline fun <T> Iterable<T>.none(): Boolean = !any()

public inline fun <T> Iterable<T>.none(predicate: (T) -> Boolean): Boolean {
    if (this is Collection<*> && isEmpty()) return true
    var found = false
    for (element in this) {
        if (predicate(element)) {
            found = true
            break
        }
    }
    return !found
}

public inline fun <T> Iterable<T>.all(predicate: (T) -> Boolean): Boolean {
    if (this is Collection<*> && isEmpty()) return true
    var holds = true
    for (element in this) {
        if (!predicate(element)) {
            holds = false
            break
        }
    }
    return holds
}

/** Fails when there is no element (Kotlin: `NoSuchElementException`). */
public inline fun <T> Iterable<T>.first(): T {
    val list = this as? List<T>
    if (list != null) return list.first()
    for (element in this) {
        return element
    }
    panicEmptyCollection("Collection is empty.")
}

/** The first element for which [predicate] holds; the scan stops there. Fails when there is none. */
public inline fun <T> Iterable<T>.first(predicate: (T) -> Boolean): T {
    for (element in this) {
        if (predicate(element)) {
            return element
        }
    }
    panicEmptyCollection("Collection contains no element matching the predicate.")
}

public inline fun <T> Iterable<T>.forEach(action: (T) -> Unit) {
    for (element in this) {
        action(element)
    }
}

public inline fun <T, R> Iterable<T>.map(transform: (T) -> R): List<R> {
    val result = mutableListOf<R>()
    for (element in this) {
        result.add(transform(element))
    }
    return result
}

public inline fun <T> Iterable<T>.filter(predicate: (T) -> Boolean): List<T> {
    val result = mutableListOf<T>()
    for (element in this) {
        if (predicate(element)) {
            result.add(element)
        }
    }
    return result
}

/** The elements as a new list, in the order of the iteration. */
public inline fun <T> Iterable<T>.toList(): List<T> {
    val result = mutableListOf<T>()
    for (element in this) {
        result.add(element)
    }
    return result
}

public inline fun <T> Iterable<T>.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String {
    val result = StringBuilder(prefix)
    var first = true
    for (element in this) {
        if (!first) {
            result.append(separator)
        }
        first = false
        result.append(element.toString())
    }
    return result.append(postfix).toString()
}

public inline fun <T> Iterable<T>.joinToString(
    separator: String = ", ",
    prefix: String = "",
    postfix: String = "",
    transform: (T) -> CharSequence,
): String {
    val result = StringBuilder(prefix)
    var first = true
    for (element in this) {
        if (!first) {
            result.append(separator)
        }
        first = false
        result.append(transform(element))
    }
    return result.append(postfix).toString()
}
