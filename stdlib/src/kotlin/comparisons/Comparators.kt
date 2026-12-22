// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.comparisons
import gokotlin.internal.GoIntrinsic

/**
 * The order of two values of any `Comparable` type: numbers, `String`, `Char`, `Boolean`, enums and classes with `compareTo` (`rt.CompareValues`); `null` is the least
 * (Kotlin's `compareValues`). The key selectors of [compareBy] and [thenBy] return a `Comparable<*>?` as Kotlin's own, so `compareBy<Item> { it.size }` has one type argument.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CompareValues(\$0, \$1)")
public fun <T:Comparable<*>> compareValues(a: T?, b: T?): Int

/** The order of the values of [selector]: `list.sortedWith(compareBy { it.length })`. */
public inline fun <T> compareBy(crossinline selector: (T) -> Comparable<*>?): Comparator<T> = Comparator { a, b -> compareValues(selector(a), selector(b)) }

/** As [compareBy], the larger values first. */
public inline fun <T> compareByDescending(crossinline selector: (T) -> Comparable<*>?): Comparator<T> = Comparator { a, b -> compareValues(selector(b), selector(a)) }

/** This order, and for the values it calls equal the order of [selector]. */
public inline fun <T> Comparator<T>.thenBy(crossinline selector: (T) -> Comparable<*>?): Comparator<T> {
    val first = this
    return Comparator { a, b ->
        val c = first.compare(a, b)
        if (c != 0) c else compareValues(selector(a), selector(b))
    }
}

/** As [thenBy], the larger values first. */
public inline fun <T> Comparator<T>.thenByDescending(crossinline selector: (T) -> Comparable<*>?): Comparator<T> {
    val first = this
    return Comparator { a, b ->
        val c = first.compare(a, b)
        if (c != 0) c else compareValues(selector(b), selector(a))
    }
}

/** This order, and for the values it calls equal the order of [comparator]. */
public inline infix fun <T> Comparator<T>.then(comparator: Comparator<in T>): Comparator<T> {
    val first = this
    return Comparator { a, b ->
        val c = first.compare(a, b)
        if (c != 0) c else comparator.compare(a, b)
    }
}

/** The opposite order. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReverseComparator(\$0)")
public fun <T> Comparator<T>.reversed(): Comparator<T>
