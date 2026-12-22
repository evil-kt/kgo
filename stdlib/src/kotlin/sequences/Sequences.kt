// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin.sequences

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import gokotlin.internal.seq
import kotlin.collections.panicEmptyCollection

// Kotlin/Go keeps an iterator factory and a Go traversal in KSequence.
// Acquiring a cursor, checking availability and consuming an element
// are separate operations. The source backend uses iter.Seq directly.

/** A lazy sequence. Custom implementations return an iterator for each traversal. */
public interface Sequence<out T> {
    public companion object {
        @ExperimentalCollectionLiteralsApi
        public inline operator fun <E> of(): Sequence<E> = emptySequence<E>()
        @ExperimentalCollectionLiteralsApi
        public inline operator fun <E> of(element: E): Sequence<E> = sequenceOf(element)
        @ExperimentalCollectionLiteralsApi
        @GoIntrinsic("slices.Values([]\$T0{\$0})")
        public operator fun <E> of(vararg elements: E): Sequence<E>
    }
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqIterator(\$0)")
    public operator fun iterator(): Iterator<T>
}

// ------------------------------------------------------------ sources

/** `emptySequence<T>()`. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.EmptySequence[\$T0]()")
public fun <T> emptySequence(): Sequence<T>

/** The elements in order: Go's `slices.Values([]T{...})`. */
@GoIntrinsic("slices.Values([]\$T0{\$0})")
public fun <T> sequenceOf(vararg elements: T): Sequence<T>

@GoIntrinsic("slices.Values([]\$T0{\$0})")
public fun <T> sequenceOf(element: T): Sequence<T>

public inline fun <T> sequenceOf(): Sequence<T> = emptySequence()

/** A sequence is its own `asSequence()`. */
public inline fun <T> Sequence<T>.asSequence(): Sequence<T> = this

/** `(a..b).asSequence()`, `(a until b).asSequence()` of `Int` and `Long`: the backend makes it `rt.SeqRange(a, b)` (a range is no value, only these two shapes are read). */
public fun kotlin.ranges.IntRange.asSequence(): Sequence<Int>
public fun kotlin.ranges.LongRange.asSequence(): Sequence<Long>

/** `seed, f(seed), f(f(seed)), ...` up to the first `null`; each iteration of the sequence starts again from [seed]. A `null` seed is the empty sequence. */
@kotlin.internal.LowPriorityInOverloadResolution
public inline fun <T : Any> generateSequence(seed: T?, crossinline nextFunction: (T) -> T?): Sequence<T> = seq { `yield` ->
    var current = seed
    while (current != null) {
        if (!`yield`(current!!)) {
            return@seq
        }
        current = nextFunction(current!!)
    }
}

/** The values of [nextFunction] up to the first `null`. Like Kotlin's, it can be iterated only once (`IllegalStateException` on the second iteration). */
public inline fun <T : Any> generateSequence(crossinline nextFunction: () -> T?): Sequence<T> {
    return seq<T> { `yield` ->
        while (true) {
            val next = nextFunction()
            if (next == null || !`yield`(next!!)) {
                return@seq
            }
        }
    }.constrainOnce()
}

/** The first value is [seedFunction]'s (called on each iteration), then each next one from the previous; it ends at the first `null`. */
public inline fun <T : Any> generateSequence(crossinline seedFunction: () -> T?, crossinline nextFunction: (T) -> T?): Sequence<T> = seq { `yield` ->
    var current = seedFunction()
    while (current != null) {
        if (!`yield`(current!!)) {
            return@seq
        }
        current = nextFunction(current!!)
    }
}

// ------------------------------------------------------------ lazy operators (rt/seq.go)

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqMap(\$0, \$1)")
public fun <T, R> Sequence<T>.map(transform: (T) -> R): Sequence<R>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqMapIndexed(\$0, \$1)")
public fun <T, R> Sequence<T>.mapIndexed(transform: (index: Int, T) -> R): Sequence<R>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqFilter(\$0, \$1)")
public fun <T> Sequence<T>.filter(predicate: (T) -> Boolean): Sequence<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqFilterNot(\$0, \$1)")
public fun <T> Sequence<T>.filterNot(predicate: (T) -> Boolean): Sequence<T>

/** [action] runs for each element as it passes through, before the next operator sees it. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqOnEach(\$0, \$1)")
public fun <T> Sequence<T>.onEach(action: (T) -> Unit): Sequence<T>

/** The source is not asked for an element after the [n]-th, so `take(3)` ends an infinite sequence. A negative [n] throws `IllegalArgumentException` at once. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqTake(\$0, \$1)")
public fun <T> Sequence<T>.take(n: Int): Sequence<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqDrop(\$0, \$1)")
public fun <T> Sequence<T>.drop(n: Int): Sequence<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqTakeWhile(\$0, \$1)")
public fun <T> Sequence<T>.takeWhile(predicate: (T) -> Boolean): Sequence<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqDropWhile(\$0, \$1)")
public fun <T> Sequence<T>.dropWhile(predicate: (T) -> Boolean): Sequence<T>

@OverloadResolutionByLambdaReturnType
public inline fun <T,R> Sequence<T>.flatMap(crossinline transform:(T)->Iterable<R>):Sequence<R> =
    map { transform(it).asSequence() }.flatten()

@OverloadResolutionByLambdaReturnType
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqFlatMap(\$0, \$1)")
public fun <T, R> Sequence<T>.flatMap(transform: (T) -> Sequence<R>): Sequence<R>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqFlatten(\$0)")
public fun <T> Sequence<Sequence<T>>.flatten(): Sequence<T>

/** The pairs of the elements at the same position, until the shorter sequence ends. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqZip(\$0, \$1)")
public infix fun <T, R> Sequence<T>.zip(other: Sequence<R>): Sequence<Pair<T, R>>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqZipWith(\$0, \$1, \$2)")
public fun <T, R, V> Sequence<T>.zip(other: Sequence<R>, transform: (a: T, b: R) -> V): Sequence<V>

/** Lists of [size] elements, the last one possibly shorter. A [size] below 1 throws `IllegalArgumentException` at once. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqChunked(\$0, \$1)")
public fun <T> Sequence<T>.chunked(size: Int): Sequence<List<T>>

/** The index starts at zero for each traversal of the sequence. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqIndexedValues(\$0)")
public fun <T> Sequence<T>.withIndex(): Sequence<IndexedValue<T>>

// The operators that look at the element itself are Kotlin over `seq { yield -> ... }`: equality (`distinct`), a nullable result (`mapNotNull`), the order of
// the elements (`sorted`, which collects the source when the sorted sequence is iterated, as Kotlin does).

public inline fun <T, R : Any> Sequence<T>.mapNotNull(crossinline transform: (T) -> R?): Sequence<R> = seq { `yield` ->
    for (element in this) {
        val mapped = transform(element)
        if (mapped != null && !`yield`(mapped!!)) {
            return@seq
        }
    }
}

public inline fun <T : Any> Sequence<T?>.filterNotNull(): Sequence<T> = seq { `yield` ->
    for (element in this) {
        if (element != null && !`yield`(element!!)) {
            return@seq
        }
    }
}

/** Each element once, in the order of its first occurrence; the elements seen so far are kept in a set while the sequence is iterated. */
public inline fun <T> Sequence<T>.distinct(): Sequence<T> = seq { `yield` ->
    val seen = mutableSetOf<T>()
    for (element in this) {
        if (!seen.contains(element)) {
            seen.add(element)
            if (!`yield`(element)) {
                return@seq
            }
        }
    }
}

public inline fun <T : Comparable<T>> Sequence<T>.sorted(): Sequence<T> = seq { `yield` ->
    for (element in this.toList().sorted()) {
        if (!`yield`(element)) {
            return@seq
        }
    }
}

public inline fun <T : Comparable<T>> Sequence<T>.sortedDescending(): Sequence<T> = seq { `yield` ->
    for (element in this.toList().sortedDescending()) {
        if (!`yield`(element)) {
            return@seq
        }
    }
}

/** Stable; the keys are ordered as Kotlin orders them (`rt.Compare`), the selector is called for each comparison. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqSortedBy(\$0, \$1)")
public fun <T, K : Comparable<K>> Sequence<T>.sortedBy(selector: (T) -> K?): Sequence<T>

// ------------------------------------------------------------ terminal operations (plain Go loops, like the collection operators)

/** A new list; an empty sequence is an empty list. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqToList(\$0)")
public fun <T> Sequence<T>.toList(): List<T>

public inline fun <T> Sequence<T>.toMutableList(): MutableList<T> {
    val result = mutableListOf<T>()
    for (element in this) {
        result.add(element)
    }
    return result
}

public inline fun <T> Sequence<T>.toSet(): Set<T> {
    val result = mutableSetOf<T>()
    for (element in this) {
        result.add(element)
    }
    return result
}

public inline fun <T> Sequence<T>.forEach(action: (T) -> Unit) {
    for (element in this) {
        action(element)
    }
}

public inline fun <T> Sequence<T>.forEachIndexed(action: (index: Int, T) -> Unit) {
    var index = 0
    for (element in this) {
        action(index, element)
        index++
    }
}

public inline fun <T, R> Sequence<T>.fold(initial: R, operation: (acc: R, T) -> R): R {
    var accumulator = initial
    for (element in this) {
        accumulator = operation(accumulator, element)
    }
    return accumulator
}

/** Fails on an empty sequence (Kotlin: `UnsupportedOperationException`). */
public inline fun <S, T : S> Sequence<T>.reduce(operation: (acc: S, T) -> S): S {
    val cursor = iterator()
    if (!cursor.hasNext()) throw UnsupportedOperationException("Empty sequence can't be reduced.")
    var accumulator: S = cursor.next()
    while (cursor.hasNext()) {
        accumulator = operation(accumulator, cursor.next())
    }
    return accumulator
}

public inline fun <T> Sequence<T>.count(): Int {
    var count = 0
    for (element in this) {
        count++
        if (count < 0) throw ArithmeticException("Count overflow has happened.")
    }
    return count
}

public inline fun <T> Sequence<T>.count(predicate: (T) -> Boolean): Int {
    var count = 0
    for (element in this) {
        if (predicate(element)) {
            count++
            if (count < 0) throw ArithmeticException("Count overflow has happened.")
        }
    }
    return count
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqAny(\$0)")
public fun <T> Sequence<T>.any(): Boolean

public inline fun <T> Sequence<T>.any(predicate: (T) -> Boolean): Boolean {
    for (element in this) {
        if (predicate(element)) {
            return true
        }
    }
    return false
}

public inline fun <T> Sequence<T>.none(): Boolean = !any()

public inline fun <T> Sequence<T>.none(predicate: (T) -> Boolean): Boolean {
    for (element in this) {
        if (predicate(element)) {
            return false
        }
    }
    return true
}

public inline fun <T> Sequence<T>.all(predicate: (T) -> Boolean): Boolean {
    for (element in this) {
        if (!predicate(element)) {
            return false
        }
    }
    return true
}

public inline operator fun <T> Sequence<T>.contains(element: T): Boolean {
    for (candidate in this) {
        if (candidate == element) {
            return true
        }
    }
    return false
}

/** Fails on an empty sequence (`NoSuchElementException`). */
public inline fun <T> Sequence<T>.first(): T {
    for (element in this) {
        return element
    }
    panicEmptyCollection("Sequence is empty.")
}

public inline fun <T> Sequence<T>.first(predicate: (T) -> Boolean): T {
    for (element in this) {
        if (predicate(element)) {
            return element
        }
    }
    panicEmptyCollection("Sequence contains no element matching the predicate.")
}

public inline fun <T> Sequence<T>.firstOrNull(): T? {
    for (element in this) {
        return element
    }
    return null
}

public inline fun <T> Sequence<T>.firstOrNull(predicate: (T) -> Boolean): T? {
    for (element in this) {
        if (predicate(element)) {
            return element
        }
    }
    return null
}

public inline fun <T> Sequence<T>.find(predicate: (T) -> Boolean): T? {
    for (element in this) {
        if (predicate(element)) {
            return element
        }
    }
    return null
}

/** Fails on an empty sequence (`NoSuchElementException`); the whole sequence is read. */
public inline fun <T> Sequence<T>.last(): T {
    val cursor = iterator()
    if (!cursor.hasNext()) panicEmptyCollection("Sequence is empty.")
    var result = cursor.next()
    while (cursor.hasNext()) result = cursor.next()
    return result
}

public inline fun <T> Sequence<T>.lastOrNull(): T? {
    var result: T? = null
    for (item in this) result = item
    return result
}

/** Fails with `IndexOutOfBoundsException` when the sequence has no element at [index]; the source is read up to it only. */
public inline fun <T> Sequence<T>.elementAt(index: Int): T {
    if (index >= 0) {
        var position = 0
        for (element in this) if (position++ == index) return element
    }
    throw IndexOutOfBoundsException("Sequence doesn't contain element at index $index.")
}

public inline fun <T> Sequence<T>.elementAtOrNull(index: Int): T? {
    if (index < 0) return null
    var position = 0
    for (element in this) if (position++ == index) return element
    return null
}

public inline fun <T : Comparable<T>> Sequence<T>.max(): T {
    val cursor = iterator()
    if (!cursor.hasNext()) throw NoSuchElementException()
    var best = cursor.next()
    while (cursor.hasNext()) {
        val item = cursor.next()
        if (best < item) best = item
    }
    return best
}

public inline fun <T : Comparable<T>> Sequence<T>.min(): T {
    val cursor = iterator()
    if (!cursor.hasNext()) throw NoSuchElementException()
    var best = cursor.next()
    while (cursor.hasNext()) {
        val item = cursor.next()
        if (best > item) best = item
    }
    return best
}

public inline fun <T : Comparable<T>> Sequence<T>.maxOrNull(): T? {
    val cursor = iterator()
    if (!cursor.hasNext()) return null
    var best = cursor.next()
    while (cursor.hasNext()) {
        val item = cursor.next()
        if (best < item) best = item
    }
    return best
}

public inline fun <T : Comparable<T>> Sequence<T>.minOrNull(): T? {
    val cursor = iterator()
    if (!cursor.hasNext()) return null
    var best = cursor.next()
    while (cursor.hasNext()) {
        val item = cursor.next()
        if (best > item) best = item
    }
    return best
}

public inline fun Sequence<Int>.sum(): Int {
    var total = 0
    for (element in this) {
        total += element
    }
    return total
}

public inline fun Sequence<Long>.sum(): Long {
    var total = 0L
    for (element in this) {
        total += element
    }
    return total
}

public inline fun Sequence<Double>.sum(): Double {
    var total = 0.0
    for (element in this) {
        total += element
    }
    return total
}

/** The mean as a `Double`; NaN for an empty sequence. */
public inline fun Sequence<Int>.average(): Double {
    var total = 0.0
    var count = 0
    for (element in this) {
        total += element.toDouble()
        count++
    }
    return total / count.toDouble()
}

public inline fun Sequence<Double>.average(): Double {
    var total = 0.0
    var count = 0
    for (element in this) {
        total += element
        count++
    }
    return total / count.toDouble()
}

public inline fun <T> Sequence<T>.sumOf(selector: (T) -> Int): Int {
    var total = 0
    for (element in this) {
        total += selector(element)
    }
    return total
}

@OverloadResolutionByLambdaReturnType
public inline fun <T> Sequence<T>.sumOf(selector: (T) -> Long): Long {
    var total = 0L
    for (element in this) {
        total += selector(element)
    }
    return total
}

@OverloadResolutionByLambdaReturnType
public inline fun <T> Sequence<T>.sumOf(selector: (T) -> Double): Double {
    var total = 0.0
    for (element in this) {
        total += selector(element)
    }
    return total
}

public inline fun <T> Sequence<T>.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String {
    val result = StringBuilder(prefix)
    var index = 0
    for (element in this) {
        if (index > 0) {
            result.append(separator)
        }
        index++
        result.append(element.toString())
    }
    return result.append(postfix).toString()
}

public inline fun <T> Sequence<T>.joinToString(
    separator: String = ", ",
    prefix: String = "",
    postfix: String = "",
    transform: (T) -> CharSequence,
): String {
    val result = StringBuilder(prefix)
    var index = 0
    for (element in this) {
        if (index > 0) {
            result.append(separator)
        }
        index++
        result.append(transform(element))
    }
    return result.append(postfix).toString()
}

// A new continuation is created for each traversal.
@kotlin.coroutines.RestrictsSuspension
@GoRuntime("SequenceScope")
public abstract class SequenceScope<in T> private constructor() {
    @GoIntrinsic("\$0.Yield(ctx, \$1)", statement = true)
    public abstract suspend fun yield(value: T)
    @GoIntrinsic("\$0.YieldElements(ctx, \$1)", statement = true)
    public abstract suspend fun yieldAll(elements: Iterable<T>)
    @GoIntrinsic("\$0.YieldIterator(ctx, \$1)", statement = true)
    public abstract suspend fun yieldAll(iterator: Iterator<T>)
    @GoIntrinsic("\$0.YieldAll(ctx, \$1)", statement = true)
    public abstract suspend fun yieldAll(sequence: Sequence<T>)
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewSequence(\$0)")
public fun <T> sequence(@BuilderInference block: suspend SequenceScope<T>.() -> Unit): Sequence<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewSequenceIterator(\$0)")
public fun <T> iterator(@BuilderInference block: suspend SequenceScope<T>.() -> Unit): Iterator<T>
