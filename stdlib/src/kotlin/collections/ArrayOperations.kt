// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "NOTHING_TO_INLINE")

package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.arrayCopyInto

/** Valid positions, including the empty range when size is zero. */
public inline val <T> Array<out T>.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val BooleanArray.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val CharArray.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val ByteArray.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val ShortArray.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val IntArray.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val LongArray.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val FloatArray.indices: kotlin.ranges.IntRange get() = 0..size - 1
public inline val DoubleArray.indices: kotlin.ranges.IntRange get() = 0..size - 1

/** P-83: `len(a) == 0` / `len(a) > 0`. */
@GoIntrinsic("len(\$0) == 0")
public fun <T> Array<out T>.isEmpty(): Boolean
@GoIntrinsic("len(\$0) > 0")
public fun <T> Array<out T>.isNotEmpty(): Boolean
public inline fun BooleanArray.isEmpty(): Boolean = size == 0
public inline fun BooleanArray.isNotEmpty(): Boolean = size > 0
public inline fun CharArray.isEmpty(): Boolean = size == 0
public inline fun CharArray.isNotEmpty(): Boolean = size > 0
public inline fun ByteArray.isEmpty(): Boolean = size == 0
public inline fun ByteArray.isNotEmpty(): Boolean = size > 0
public inline fun ShortArray.isEmpty(): Boolean = size == 0
public inline fun ShortArray.isNotEmpty(): Boolean = size > 0
public inline fun IntArray.isEmpty(): Boolean = size == 0
public inline fun IntArray.isNotEmpty(): Boolean = size > 0
public inline fun LongArray.isEmpty(): Boolean = size == 0
public inline fun LongArray.isNotEmpty(): Boolean = size > 0
public inline fun FloatArray.isEmpty(): Boolean = size == 0
public inline fun FloatArray.isNotEmpty(): Boolean = size > 0
public inline fun DoubleArray.isEmpty(): Boolean = size == 0
public inline fun DoubleArray.isNotEmpty(): Boolean = size > 0

/** Indexing is lazy and observes later changes to array elements. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun <T> Array<out T>.withIndex(): Iterable<IndexedValue<T>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun BooleanArray.withIndex(): Iterable<IndexedValue<Boolean>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun CharArray.withIndex(): Iterable<IndexedValue<Char>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun ByteArray.withIndex(): Iterable<IndexedValue<Byte>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun ShortArray.withIndex(): Iterable<IndexedValue<Short>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun IntArray.withIndex(): Iterable<IndexedValue<Int>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun LongArray.withIndex(): Iterable<IndexedValue<Long>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun FloatArray.withIndex(): Iterable<IndexedValue<Float>>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexArray(\$0)")
public fun DoubleArray.withIndex(): Iterable<IndexedValue<Double>>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun <T> Array<T>.copyOf(): Array<T>

/** The elements from [fromIndex] (inclusive) to [toIndex] (exclusive) as a new array; a [toIndex] beyond the size is a Go slice-bounds panic (Kotlin: an exception). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun <T> Array<T>.copyOfRange(fromIndex: Int, toIndex: Int): Array<T>

public inline fun <T> Array<T>.fill(element: T, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

/** Equal sizes and equal elements (`rt.Equals`, so a class with an `equals` is compared by it). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayShallowEqual(\$0, \$1)")
public infix fun <T> Array<T>.contentEquals(other: Array<T>): Boolean

/** `[a, b]`, the text of a list. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayContentText(\$0)")
public fun <T> Array<T>.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun <T> Array<out T>.toList(): List<T>

/** `x in array` (P-114, Q453): [element] equals one of the elements, by the equality of `==` like `List.contains` (P-176: `slices.Contains` for Int / String / an enum). */
@GoIntrinsic("slices.Contains(\$0, \$1)", equalsTarget = "`github.com/evil-kt/kgo/rt`.ListContains(\$0, \$1)")
public operator fun <T> Array<out T>.contains(element: T): Boolean

/** The index of the first element equal to [element] (`==`), or -1 (P-176). */
@GoIntrinsic("slices.Index(\$0, \$1)", equalsTarget = "`github.com/evil-kt/kgo/rt`.ListIndexOf(\$0, \$1)")
public fun <T> Array<out T>.indexOf(element: T): Int

/** The index of the last element equal to [element] (`==`), or -1 (P-176). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.LastIndex(\$0, \$1)", equalsTarget = "`github.com/evil-kt/kgo/rt`.ListLastIndexOf(\$0, \$1)")
public fun <T> Array<out T>.lastIndexOf(element: T): Int

@GoIntrinsic("append(\$R{}, \$0...)")
public fun BooleanArray.copyOf(): BooleanArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun BooleanArray.copyOf(newSize: Int): BooleanArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun BooleanArray.copyOfRange(fromIndex: Int, toIndex: Int): BooleanArray

public inline fun BooleanArray.fill(element: Boolean, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("slices.Equal(\$0, \$1)")
public infix fun BooleanArray.contentEquals(other: BooleanArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun BooleanArray.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun BooleanArray.toList(): List<Boolean>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun CharArray.copyOf(): CharArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun CharArray.copyOf(newSize: Int): CharArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun CharArray.copyOfRange(fromIndex: Int, toIndex: Int): CharArray

public inline fun CharArray.fill(element: Char, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("slices.Equal(\$0, \$1)")
public infix fun CharArray.contentEquals(other: CharArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun CharArray.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun CharArray.toList(): List<Char>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun ByteArray.copyOf(): ByteArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun ByteArray.copyOf(newSize: Int): ByteArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun ByteArray.copyOfRange(fromIndex: Int, toIndex: Int): ByteArray

/** `a + b`: a new array with the elements of both (P-231, GK-076): one allocation of the joint size, never the memory of `a` or `b`, also when one is empty. */
@GoIntrinsic("append(append(make(\$R, 0, len(\$0)+len(\$1)), \$0...), \$1...)")
public operator fun ByteArray.plus(elements: ByteArray): ByteArray

/** `a + b`: a new array with the elements of `a` and then [element] (P-231). */
@GoIntrinsic("append(append(make(\$R, 0, len(\$0)+1), \$0...), \$1)")
public operator fun ByteArray.plus(element: Byte): ByteArray

public inline fun ByteArray.fill(element: Byte, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("slices.Equal(\$0, \$1)")
public infix fun ByteArray.contentEquals(other: ByteArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun ByteArray.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun ByteArray.toList(): List<Byte>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun ShortArray.copyOf(): ShortArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun ShortArray.copyOf(newSize: Int): ShortArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun ShortArray.copyOfRange(fromIndex: Int, toIndex: Int): ShortArray

public inline fun ShortArray.fill(element: Short, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("slices.Equal(\$0, \$1)")
public infix fun ShortArray.contentEquals(other: ShortArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun ShortArray.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun ShortArray.toList(): List<Short>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun IntArray.copyOf(): IntArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun IntArray.copyOf(newSize: Int): IntArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun IntArray.copyOfRange(fromIndex: Int, toIndex: Int): IntArray

public inline fun IntArray.fill(element: Int, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayContentEqual(`github.com/evil-kt/kgo/rt`.NormalizeInts(\$0), `github.com/evil-kt/kgo/rt`.NormalizeInts(\$1))")
public infix fun IntArray.contentEquals(other: IntArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayContentText(`github.com/evil-kt/kgo/rt`.NormalizeInts(\$0))")
public fun IntArray.contentToString(): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NormalizeInts(\$0)")
public fun IntArray.toList(): List<Int>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun LongArray.copyOf(): LongArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun LongArray.copyOf(newSize: Int): LongArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun LongArray.copyOfRange(fromIndex: Int, toIndex: Int): LongArray

public inline fun LongArray.fill(element: Long, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("slices.Equal(\$0, \$1)")
public infix fun LongArray.contentEquals(other: LongArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun LongArray.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun LongArray.toList(): List<Long>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun FloatArray.copyOf(): FloatArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun FloatArray.copyOf(newSize: Int): FloatArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun FloatArray.copyOfRange(fromIndex: Int, toIndex: Int): FloatArray

public inline fun FloatArray.fill(element: Float, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Equals(\$0, \$1)")
public infix fun FloatArray.contentEquals(other: FloatArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun FloatArray.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun FloatArray.toList(): List<Float>

@GoIntrinsic("append(\$R{}, \$0...)")
public fun DoubleArray.copyOf(): DoubleArray

/** A copy of [newSize] elements: shorter cuts, longer is padded with zeros. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Resize(\$0, \$1)")
public fun DoubleArray.copyOf(newSize: Int): DoubleArray

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayCopyRange(\$0,\$1,\$2)")
public fun DoubleArray.copyOfRange(fromIndex: Int, toIndex: Int): DoubleArray

public inline fun DoubleArray.fill(element: Double, fromIndex: Int = 0, toIndex: Int = size) {
    checkFillRange(size, fromIndex, toIndex)
    for (i in fromIndex until toIndex) this[i] = element
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Equals(\$0, \$1)")
public infix fun DoubleArray.contentEquals(other: DoubleArray): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun DoubleArray.contentToString(): String

@GoIntrinsic("append(\$R{}, \$0...)")
public fun DoubleArray.toList(): List<Double>

// ------------------------------------------------------------ slices (P-146, Q53)
// `first`, `last`, `firstOrNull`, `lastOrNull`, `drop`, `take`, `dropLast` and `takeLast` run the `List` code over `asList()`
// (the same memory), so `drop` / `take` return a copy as the `List` forms do; a negative count drops or takes nothing, as the `List` forms.

public inline fun <T> Array<out T>.first(): T = asList().first()
public inline fun <T> Array<out T>.last(): T = asList().last()
public inline fun <T> Array<out T>.firstOrNull(): T? = asList().firstOrNull()
public inline fun <T> Array<out T>.lastOrNull(): T? = asList().lastOrNull()
public inline fun <T> Array<out T>.drop(n: Int): List<T> = asList().drop(n)
public inline fun <T> Array<out T>.take(n: Int): List<T> = asList().take(n)
public inline fun <T> Array<out T>.dropLast(n: Int): List<T> = asList().dropLast(n)
public inline fun <T> Array<out T>.takeLast(n: Int): List<T> = asList().takeLast(n)

// ------------------------------------------------------------ collection operations (P-263, GK-103)
// The `List` operations of an `Array<out T>` (a `vararg` parameter is one) run the `List` code over `asList()` (the same memory):
// the inlined body is a `for range` over the slice, no copy first. The result is a `List`, as in Kotlin.

public inline fun <T, R> Array<out T>.map(transform: (T) -> R): List<R> = asList().map(transform)
public inline fun <T, R> Array<out T>.mapIndexed(transform: (index: Int, T) -> R): List<R> = asList().mapIndexed(transform)
public inline fun <T, R : Any> Array<out T>.mapNotNull(transform: (T) -> R?): List<R> = asList().mapNotNull(transform)
public inline fun <T> Array<out T>.filter(predicate: (T) -> Boolean): List<T> = asList().filter(predicate)
public inline fun <T> Array<out T>.filterNot(predicate: (T) -> Boolean): List<T> = asList().filterNot(predicate)
public inline fun <T> Array<out T>.forEach(action: (T) -> Unit) = asList().forEach(action)
public inline fun <T> Array<out T>.forEachIndexed(action: (index: Int, T) -> Unit) = asList().forEachIndexed(action)
public inline fun <T> Array<out T>.any(): Boolean = size > 0
public inline fun <T> Array<out T>.any(predicate: (T) -> Boolean): Boolean = asList().any(predicate)
public inline fun <T> Array<out T>.none(): Boolean = size == 0
public inline fun <T> Array<out T>.none(predicate: (T) -> Boolean): Boolean = asList().none(predicate)
public inline fun <T> Array<out T>.all(predicate: (T) -> Boolean): Boolean = asList().all(predicate)
public inline fun <T> Array<out T>.count(): Int = size
public inline fun <T> Array<out T>.count(predicate: (T) -> Boolean): Int = asList().count(predicate)
public inline fun <T> Array<out T>.find(predicate: (T) -> Boolean): T? = asList().find(predicate)
public inline fun <T> Array<out T>.firstOrNull(predicate: (T) -> Boolean): T? = asList().firstOrNull(predicate)
public inline fun <T> Array<out T>.lastOrNull(predicate: (T) -> Boolean): T? = asList().lastOrNull(predicate)
public inline fun <T> Array<out T>.sumOf(selector: (T) -> Int): Int = asList().sumOf(selector)
@OverloadResolutionByLambdaReturnType
public inline fun <T> Array<out T>.sumOf(selector: (T) -> Long): Long = asList().sumOf(selector)
@OverloadResolutionByLambdaReturnType
public inline fun <T> Array<out T>.sumOf(selector: (T) -> Double): Double = asList().sumOf(selector)
public inline fun <T, K, V> Array<out T>.associate(transform: (T) -> Pair<K, V>): Map<K, V> = asList().associate(transform)
public inline fun <T, K> Array<out T>.associateBy(keySelector: (T) -> K): Map<K, T> = asList().associateBy(keySelector)
public inline fun <T, V> Array<out T>.associateWith(valueSelector: (T) -> V): Map<T, V> = asList().associateWith(valueSelector)
public inline fun <T, K> Array<out T>.groupBy(keySelector: (T) -> K): Map<K, List<T>> = asList().groupBy(keySelector)
@OverloadResolutionByLambdaReturnType
public inline fun <T, R> Array<out T>.flatMap(transform: (T) -> Iterable<R>): List<R> =
    flatMapTo(mutableListOf<R>(), transform)
@OverloadResolutionByLambdaReturnType
public inline fun <T, R> Array<out T>.flatMap(transform: (T) -> kotlin.sequences.Sequence<R>): List<R> =
    flatMapTo(mutableListOf<R>(), transform)
public inline fun <T, K : Comparable<K>> Array<out T>.sortedBy(crossinline selector: (T) -> K?): List<T> = asList().sortedBy(selector)
public inline fun <T> Array<out T>.toSet(): Set<T> = asList().toSet()
public inline fun <T> Array<out T>.toMutableList(): MutableList<T> = asList().toMutableList()
public inline fun <T> Array<out T>.reversed(): List<T> = asList().reversed()
public inline fun BooleanArray.first(): Boolean = asList().first()
public inline fun BooleanArray.last(): Boolean = asList().last()
public inline fun BooleanArray.firstOrNull(): Boolean? = asList().firstOrNull()
public inline fun BooleanArray.lastOrNull(): Boolean? = asList().lastOrNull()
public inline fun BooleanArray.drop(n: Int): List<Boolean> = asList().drop(n)
public inline fun BooleanArray.take(n: Int): List<Boolean> = asList().take(n)
public inline fun BooleanArray.dropLast(n: Int): List<Boolean> = asList().dropLast(n)
public inline fun BooleanArray.takeLast(n: Int): List<Boolean> = asList().takeLast(n)
public inline fun CharArray.first(): Char = asList().first()
public inline fun CharArray.last(): Char = asList().last()
public inline fun CharArray.firstOrNull(): Char? = asList().firstOrNull()
public inline fun CharArray.lastOrNull(): Char? = asList().lastOrNull()
public inline fun CharArray.drop(n: Int): List<Char> = asList().drop(n)
public inline fun CharArray.take(n: Int): List<Char> = asList().take(n)
public inline fun CharArray.dropLast(n: Int): List<Char> = asList().dropLast(n)
public inline fun CharArray.takeLast(n: Int): List<Char> = asList().takeLast(n)
public inline fun ByteArray.first(): Byte = asList().first()
public inline fun ByteArray.last(): Byte = asList().last()
public inline fun ByteArray.firstOrNull(): Byte? = asList().firstOrNull()
public inline fun ByteArray.lastOrNull(): Byte? = asList().lastOrNull()
public inline fun ByteArray.drop(n: Int): List<Byte> = asList().drop(n)
public inline fun ByteArray.take(n: Int): List<Byte> = asList().take(n)
public inline fun ByteArray.dropLast(n: Int): List<Byte> = asList().dropLast(n)
public inline fun ByteArray.takeLast(n: Int): List<Byte> = asList().takeLast(n)
public inline fun ShortArray.first(): Short = asList().first()
public inline fun ShortArray.last(): Short = asList().last()
public inline fun ShortArray.firstOrNull(): Short? = asList().firstOrNull()
public inline fun ShortArray.lastOrNull(): Short? = asList().lastOrNull()
public inline fun ShortArray.drop(n: Int): List<Short> = asList().drop(n)
public inline fun ShortArray.take(n: Int): List<Short> = asList().take(n)
public inline fun ShortArray.dropLast(n: Int): List<Short> = asList().dropLast(n)
public inline fun ShortArray.takeLast(n: Int): List<Short> = asList().takeLast(n)
public inline fun IntArray.first(): Int = asList().first()
public inline fun IntArray.last(): Int = asList().last()
public inline fun IntArray.firstOrNull(): Int? = asList().firstOrNull()
public inline fun IntArray.lastOrNull(): Int? = asList().lastOrNull()
public inline fun IntArray.drop(n: Int): List<Int> = asList().drop(n)
public inline fun IntArray.take(n: Int): List<Int> = asList().take(n)
public inline fun IntArray.dropLast(n: Int): List<Int> = asList().dropLast(n)
public inline fun IntArray.takeLast(n: Int): List<Int> = asList().takeLast(n)
public inline fun LongArray.first(): Long = asList().first()
public inline fun LongArray.last(): Long = asList().last()
public inline fun LongArray.firstOrNull(): Long? = asList().firstOrNull()
public inline fun LongArray.lastOrNull(): Long? = asList().lastOrNull()
public inline fun LongArray.drop(n: Int): List<Long> = asList().drop(n)
public inline fun LongArray.take(n: Int): List<Long> = asList().take(n)
public inline fun LongArray.dropLast(n: Int): List<Long> = asList().dropLast(n)
public inline fun LongArray.takeLast(n: Int): List<Long> = asList().takeLast(n)
public inline fun FloatArray.first(): Float = asList().first()
public inline fun FloatArray.last(): Float = asList().last()
public inline fun FloatArray.firstOrNull(): Float? = asList().firstOrNull()
public inline fun FloatArray.lastOrNull(): Float? = asList().lastOrNull()
public inline fun FloatArray.drop(n: Int): List<Float> = asList().drop(n)
public inline fun FloatArray.take(n: Int): List<Float> = asList().take(n)
public inline fun FloatArray.dropLast(n: Int): List<Float> = asList().dropLast(n)
public inline fun FloatArray.takeLast(n: Int): List<Float> = asList().takeLast(n)
public inline fun DoubleArray.first(): Double = asList().first()
public inline fun DoubleArray.last(): Double = asList().last()
public inline fun DoubleArray.firstOrNull(): Double? = asList().firstOrNull()
public inline fun DoubleArray.lastOrNull(): Double? = asList().lastOrNull()
public inline fun DoubleArray.drop(n: Int): List<Double> = asList().drop(n)
public inline fun DoubleArray.take(n: Int): List<Double> = asList().take(n)
public inline fun DoubleArray.dropLast(n: Int): List<Double> = asList().dropLast(n)
public inline fun DoubleArray.takeLast(n: Int): List<Double> = asList().takeLast(n)

// `joinToString` (P-161, GK-020): the `List` forms over `asList()` (the same memory), so the text of an array is the text of its list.
public inline fun <T> Array<T>.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun <T> Array<T>.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (T) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun BooleanArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun BooleanArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Boolean) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun CharArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun CharArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Char) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun ByteArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun ByteArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Byte) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun ShortArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun ShortArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Short) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun IntArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun IntArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Int) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun LongArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun LongArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Long) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun FloatArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun FloatArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Float) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)
public inline fun DoubleArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String = asList().joinToString(separator, prefix, postfix)
public inline fun DoubleArray.joinToString(separator: String = ", ", prefix: String = "", postfix: String = "", transform: (Double) -> CharSequence): String = asList().joinToString(separator, prefix, postfix, transform)

// `slice(indices)` takes a range that is written at the call (`a.slice(1..2)`, `a.slice(0 until n)`, `a.slice(1..<n)`): the backend reads the two bounds
// (a range is no value) and calls `rt.SliceRange` / `rt.SliceRangeUntil`, a new list; an empty range gives an empty list, a bound outside the array a
// Go slice-bounds panic (Kotlin: an exception). A range in a variable (`a.slice(r)`) is a diagnostic (P-146, Q493).
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun <T> Array<out T>.slice(indices: kotlin.ranges.IntRange): List<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun BooleanArray.slice(indices: kotlin.ranges.IntRange): List<Boolean>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun CharArray.slice(indices: kotlin.ranges.IntRange): List<Char>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun ByteArray.slice(indices: kotlin.ranges.IntRange): List<Byte>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun ShortArray.slice(indices: kotlin.ranges.IntRange): List<Short>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun IntArray.slice(indices: kotlin.ranges.IntRange): List<Int>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun LongArray.slice(indices: kotlin.ranges.IntRange): List<Long>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun FloatArray.slice(indices: kotlin.ranges.IntRange): List<Float>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceRange(\$0, \$1)")
public fun DoubleArray.slice(indices: kotlin.ranges.IntRange): List<Double>

/**
 * The bytes `[fromIndex, toIndex)` of the array as a `ByteArray` over **the same memory** (P-312, ADR-0053): Go's `b[fromIndex:toIndex:toIndex]`, no copy. A write
 * through the view changes the array and the other way round, like [asList]; Go code that is given the view reads and fills those bytes in place
 * (`r.read(buf.view(n))`, `bytes.equal(key, buf.view(a, b))`, `binary.uvarint(buf.view(i))`). The capacity ends at [toIndex], so a Go `append`
 * to the view never writes into the array behind it. A range outside the array is a Go slice-bounds panic. Not Kotlin: use [copyOfRange] for a copy.
 */
@GoIntrinsic("\$0[\$1:\$2:\$2]")
public fun ByteArray.view(fromIndex: Int, toIndex: Int): ByteArray

/** As `view(fromIndex, size)` (P-312): the rest of the array from [fromIndex], same memory. */
@GoIntrinsic("\$0[\$1:len(\$0):len(\$0)]")
public fun ByteArray.view(fromIndex: Int): ByteArray

/**
 * The bytes as a string **without a copy** (P-333, MK-01, ADR-0053): Go's `unsafe.String`. The string shares the array's memory, so a write to the array after the call
 * changes a string (Go's rule: an immutable string must not change; map keys, `==`, hashes then break). Use it only for bytes that are not written again;
 * [decodeToString] is the copy, and a lookup `m[b.decodeToString(a, c)]` needs none. Not Kotlin.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.UnsafeString(\$0)")
public fun ByteArray.unsafeString(): String

/** As `view(from, to).unsafeString()` (P-333): the range as a string without a copy; the same hazard as [unsafeString]. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.UnsafeString(\$0[\$1:\$2:\$2])")
public fun ByteArray.unsafeString(fromIndex: Int, toIndex: Int): String

/** The bytes of the list as an array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Byte>.toByteArray(): ByteArray

// ------------------------------------------------------------ the rest of the array API (P-22, Q199)
// `copyOf(newSize)` of an `Array<T>` is an `Array<T?>`; `sort` / `sorted` use `slices.Sort` for a Go ordered element and `rt.Compare` otherwise (Double / Float: NaN last, as Kotlin);
// `sum` is a loop; `toTypedArray` and `toList` copy; `asList` is the same memory (a change of the array shows in the list, as in Kotlin); `copyInto` is `rt.CopyInto`.

/** A copy of [newSize] elements: shorter cuts, longer is padded with `null`. */
public inline fun <T> Array<T>.copyOf(newSize: Int): Array<T?> {
    val result = arrayOfNulls<T>(newSize)
    val count = if (newSize < size) newSize else size
    for (i in 0 until count) result[i] = this[i]
    return result
}

/** Sorts the array in place (stable; the order of `compareTo`). */
@GoIntrinsic("slices.Sort(\$0)", statement = true, unorderedTarget = "`github.com/evil-kt/kgo/rt`.SortInPlace(\$0)")
public fun <T : Comparable<T>> Array<out T>.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortedOrdered(\$0)", unorderedTarget = "`github.com/evil-kt/kgo/rt`.Sorted(\$0)")
public fun <T : Comparable<T>> Array<out T>.sorted(): List<T>

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun <T> Array<out T>.asList(): List<T>

public inline fun <T> Array<out T>.copyInto(destination: Array<T>, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): Array<T> =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The elements of the list as a new array. */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun <T> List<T>.toTypedArray(): Array<T>

public inline fun Array<out Int>.sum(): Int {
    var total = 0
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun Array<out Long>.sum(): Long {
    var total = 0L
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun Array<out Double>.sum(): Double {
    var total = 0.0
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun BooleanArray.copyInto(destination: BooleanArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): BooleanArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun BooleanArray.asList(): List<Boolean>

/** The elements of the list as a new array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Boolean>.toBooleanArray(): BooleanArray

public inline fun CharArray.copyInto(destination: CharArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): CharArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun CharArray.asList(): List<Char>

/** The elements of the list as a new array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Char>.toCharArray(): CharArray

/** Sorts the array in place. */
@GoIntrinsic("slices.Sort(\$0)", statement = true)
public fun CharArray.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortedOrdered(\$0)")
public fun CharArray.sorted(): List<Char>

public inline fun ByteArray.copyInto(destination: ByteArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): ByteArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun ByteArray.asList(): List<Byte>

/** Sorts the array in place. */
@GoIntrinsic("slices.Sort(\$0)", statement = true)
public fun ByteArray.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortedOrdered(\$0)")
public fun ByteArray.sorted(): List<Byte>

public inline fun ByteArray.sum(): Int {
    var total = 0
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun ShortArray.copyInto(destination: ShortArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): ShortArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun ShortArray.asList(): List<Short>

/** The elements of the list as a new array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Short>.toShortArray(): ShortArray

/** Sorts the array in place. */
@GoIntrinsic("slices.Sort(\$0)", statement = true)
public fun ShortArray.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortedOrdered(\$0)")
public fun ShortArray.sorted(): List<Short>

public inline fun ShortArray.sum(): Int {
    var total = 0
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun IntArray.copyInto(destination: IntArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): IntArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun IntArray.asList(): List<Int>

/** The elements of the list as a new array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Int>.toIntArray(): IntArray

/** Sorts the array in place. */
@GoIntrinsic("slices.Sort(\$0)", statement = true)
public fun IntArray.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortedOrdered(\$0)")
public fun IntArray.sorted(): List<Int>

public inline fun IntArray.sum(): Int {
    var total = 0
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun LongArray.copyInto(destination: LongArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): LongArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun LongArray.asList(): List<Long>

/** The elements of the list as a new array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Long>.toLongArray(): LongArray

/** Sorts the array in place. */
@GoIntrinsic("slices.Sort(\$0)", statement = true)
public fun LongArray.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortedOrdered(\$0)")
public fun LongArray.sorted(): List<Long>

public inline fun LongArray.sum(): Long {
    var total = 0L
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun FloatArray.copyInto(destination: FloatArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): FloatArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun FloatArray.asList(): List<Float>

/** The elements of the list as a new array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Float>.toFloatArray(): FloatArray

/** Sorts the array in place. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortInPlace(\$0)", statement = true)
public fun FloatArray.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Sorted(\$0)")
public fun FloatArray.sorted(): List<Float>

public inline fun FloatArray.sum(): Float {
    var total = 0.0f
    for (i in 0 until size) total += this[i]
    return total
}

public inline fun DoubleArray.copyInto(destination: DoubleArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = size): DoubleArray =
    arrayCopyInto(this, destination, destinationOffset, startIndex, endIndex)

/** The array as a list over the same memory. */
@GoIntrinsic("\$0")
public fun DoubleArray.asList(): List<Double>

/** The elements of the list as a new array (a copy). */
@GoIntrinsic("append(\$R{}, \$0...)")
public fun List<Double>.toDoubleArray(): DoubleArray

/** Sorts the array in place. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortInPlace(\$0)", statement = true)
public fun DoubleArray.sort()

/** A sorted copy as a list; the array is not changed. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Sorted(\$0)")
public fun DoubleArray.sorted(): List<Double>

public inline fun DoubleArray.sum(): Double {
    var total = 0.0
    for (i in 0 until size) total += this[i]
    return total
}

// ------------------------------------------------------------ reverse, sortDescending, min, max (P-24, Q207)
// `reverse` is `slices.Reverse`; `sortDescending` sorts, then reverses (a Go ordered element) or is `rt.SortDescendingFunc` (Double / Float / a class: Compare, NaN first);
// `min` / `max` fail on an empty array (Kotlin: NoSuchElementException); `min` / `max` of Doubles and Floats are NaN when an element is NaN, as in Kotlin (-0.0 and 0.0 are not told apart).
/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun <T> Array<T>.reverse()

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun BooleanArray.reverse()

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun CharArray.reverse()

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun ByteArray.reverse()

/** A copy of the array in reverse order (P-166: the `(ByteArray) -> ByteArray` of a Go `func([]byte) []byte`, `re.replaceAllFunc(src) { it.reversedArray() }`). */
public inline fun ByteArray.reversedArray(): ByteArray {
    val result = copyOf()
    result.reverse()
    return result
}

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun ShortArray.reverse()

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun IntArray.reverse()

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun LongArray.reverse()

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun FloatArray.reverse()

/** Reverses the array in place. */
@GoIntrinsic("slices.Reverse(\$0)", statement = true)
public fun DoubleArray.reverse()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingOrdered(\$0)", statement = true, unorderedTarget = "`github.com/evil-kt/kgo/rt`.SortDescendingFunc(\$0)")
public fun <T : Comparable<T>> Array<out T>.sortDescending()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingOrdered(\$0)", statement = true)
public fun CharArray.sortDescending()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingOrdered(\$0)", statement = true)
public fun ByteArray.sortDescending()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingOrdered(\$0)", statement = true)
public fun ShortArray.sortDescending()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingOrdered(\$0)", statement = true)
public fun IntArray.sortDescending()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingOrdered(\$0)", statement = true)
public fun LongArray.sortDescending()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingFunc(\$0)", statement = true)
public fun FloatArray.sortDescending()

/** Sorts the array in place, the greatest first. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortDescendingFunc(\$0)", statement = true)
public fun DoubleArray.sortDescending()

/** The smallest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun <T : Comparable<T>> Array<out T>.min(): T {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        if (v < best) {
            best = v
        }
    }
    return best
}

/** The greatest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun <T : Comparable<T>> Array<out T>.max(): T {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        if (v > best) {
            best = v
        }
    }
    return best
}

/** The smallest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun IntArray.min(): Int {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        if (v < best) {
            best = v
        }
    }
    return best
}

/** The greatest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun IntArray.max(): Int {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        if (v > best) {
            best = v
        }
    }
    return best
}

/** The smallest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun LongArray.min(): Long {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        if (v < best) {
            best = v
        }
    }
    return best
}

/** The greatest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun LongArray.max(): Long {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        if (v > best) {
            best = v
        }
    }
    return best
}

/** The smallest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun DoubleArray.min(): Double {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        best = kotlin.math.min(best, v)
    }
    return best
}

/** The greatest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun DoubleArray.max(): Double {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        best = kotlin.math.max(best, v)
    }
    return best
}

/** The smallest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun FloatArray.min(): Float {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        best = kotlin.math.min(best, v)
    }
    return best
}

/** The greatest element; fails on an empty array (Kotlin: NoSuchElementException). */
public inline fun FloatArray.max(): Float {
    if (size == 0) {
        panicEmptyCollection("Array is empty.")
    }
    var best = this[0]
    for (i in 1 until size) {
        val v = this[i]
        best = kotlin.math.max(best, v)
    }
    return best
}

// ------------------------------------------------------------ primitive array operations (P-335, MK-25, MK-15)
// `all`, `any`, `none`, `count`, `forEach`, `forEachIndexed`, `indexOfFirst`, `contains` and `lastIndex` of the primitive arrays run the `List` code over `asList()`
// (the same memory): the inlined body is a `for _, x := range a` loop, no copy, no closure. `x in a` is `contains`.

@get:GoIntrinsic("len(\$0) - 1")
public val BooleanArray.lastIndex: Int get() = size - 1
public inline fun BooleanArray.any(): Boolean = size > 0
public inline fun BooleanArray.none(): Boolean = size == 0
public inline fun BooleanArray.count(): Int = size
public inline fun BooleanArray.any(predicate: (Boolean) -> Boolean): Boolean = asList().any(predicate)
public inline fun BooleanArray.none(predicate: (Boolean) -> Boolean): Boolean = asList().none(predicate)
public inline fun BooleanArray.all(predicate: (Boolean) -> Boolean): Boolean = asList().all(predicate)
public inline fun BooleanArray.count(predicate: (Boolean) -> Boolean): Int = asList().count(predicate)
public inline fun BooleanArray.forEach(action: (Boolean) -> Unit) = asList().forEach(action)
public inline fun BooleanArray.forEachIndexed(action: (index: Int, Boolean) -> Unit) = asList().forEachIndexed(action)
public inline fun BooleanArray.indexOfFirst(predicate: (Boolean) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun BooleanArray.contains(element: Boolean): Boolean = asList().contains(element)

@get:GoIntrinsic("len(\$0) - 1")
public val CharArray.lastIndex: Int get() = size - 1
public inline fun CharArray.any(): Boolean = size > 0
public inline fun CharArray.none(): Boolean = size == 0
public inline fun CharArray.count(): Int = size
public inline fun CharArray.any(predicate: (Char) -> Boolean): Boolean = asList().any(predicate)
public inline fun CharArray.none(predicate: (Char) -> Boolean): Boolean = asList().none(predicate)
public inline fun CharArray.all(predicate: (Char) -> Boolean): Boolean = asList().all(predicate)
public inline fun CharArray.count(predicate: (Char) -> Boolean): Int = asList().count(predicate)
public inline fun CharArray.forEach(action: (Char) -> Unit) = asList().forEach(action)
public inline fun CharArray.forEachIndexed(action: (index: Int, Char) -> Unit) = asList().forEachIndexed(action)
public inline fun CharArray.indexOfFirst(predicate: (Char) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun CharArray.contains(element: Char): Boolean = asList().contains(element)

@get:GoIntrinsic("len(\$0) - 1")
public val ByteArray.lastIndex: Int get() = size - 1
public inline fun ByteArray.any(): Boolean = size > 0
public inline fun ByteArray.none(): Boolean = size == 0
public inline fun ByteArray.count(): Int = size
public inline fun ByteArray.any(predicate: (Byte) -> Boolean): Boolean = asList().any(predicate)
public inline fun ByteArray.none(predicate: (Byte) -> Boolean): Boolean = asList().none(predicate)
public inline fun ByteArray.all(predicate: (Byte) -> Boolean): Boolean = asList().all(predicate)
public inline fun ByteArray.count(predicate: (Byte) -> Boolean): Int = asList().count(predicate)
public inline fun ByteArray.forEach(action: (Byte) -> Unit) = asList().forEach(action)
public inline fun ByteArray.forEachIndexed(action: (index: Int, Byte) -> Unit) = asList().forEachIndexed(action)
public inline fun ByteArray.indexOfFirst(predicate: (Byte) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun ByteArray.contains(element: Byte): Boolean = asList().contains(element)

@get:GoIntrinsic("len(\$0) - 1")
public val ShortArray.lastIndex: Int get() = size - 1
public inline fun ShortArray.any(): Boolean = size > 0
public inline fun ShortArray.none(): Boolean = size == 0
public inline fun ShortArray.count(): Int = size
public inline fun ShortArray.any(predicate: (Short) -> Boolean): Boolean = asList().any(predicate)
public inline fun ShortArray.none(predicate: (Short) -> Boolean): Boolean = asList().none(predicate)
public inline fun ShortArray.all(predicate: (Short) -> Boolean): Boolean = asList().all(predicate)
public inline fun ShortArray.count(predicate: (Short) -> Boolean): Int = asList().count(predicate)
public inline fun ShortArray.forEach(action: (Short) -> Unit) = asList().forEach(action)
public inline fun ShortArray.forEachIndexed(action: (index: Int, Short) -> Unit) = asList().forEachIndexed(action)
public inline fun ShortArray.indexOfFirst(predicate: (Short) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun ShortArray.contains(element: Short): Boolean = asList().contains(element)

@get:GoIntrinsic("len(\$0) - 1")
public val IntArray.lastIndex: Int get() = size - 1
public inline fun IntArray.any(): Boolean = size > 0
public inline fun IntArray.none(): Boolean = size == 0
public inline fun IntArray.count(): Int = size
public inline fun IntArray.any(predicate: (Int) -> Boolean): Boolean = asList().any(predicate)
public inline fun IntArray.none(predicate: (Int) -> Boolean): Boolean = asList().none(predicate)
public inline fun IntArray.all(predicate: (Int) -> Boolean): Boolean = asList().all(predicate)
public inline fun IntArray.count(predicate: (Int) -> Boolean): Int = asList().count(predicate)
public inline fun IntArray.forEach(action: (Int) -> Unit) = asList().forEach(action)
public inline fun IntArray.forEachIndexed(action: (index: Int, Int) -> Unit) = asList().forEachIndexed(action)
public inline fun IntArray.indexOfFirst(predicate: (Int) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun IntArray.contains(element: Int): Boolean = asList().contains(element)

@get:GoIntrinsic("len(\$0) - 1")
public val LongArray.lastIndex: Int get() = size - 1
public inline fun LongArray.any(): Boolean = size > 0
public inline fun LongArray.none(): Boolean = size == 0
public inline fun LongArray.count(): Int = size
public inline fun LongArray.any(predicate: (Long) -> Boolean): Boolean = asList().any(predicate)
public inline fun LongArray.none(predicate: (Long) -> Boolean): Boolean = asList().none(predicate)
public inline fun LongArray.all(predicate: (Long) -> Boolean): Boolean = asList().all(predicate)
public inline fun LongArray.count(predicate: (Long) -> Boolean): Int = asList().count(predicate)
public inline fun LongArray.forEach(action: (Long) -> Unit) = asList().forEach(action)
public inline fun LongArray.forEachIndexed(action: (index: Int, Long) -> Unit) = asList().forEachIndexed(action)
public inline fun LongArray.indexOfFirst(predicate: (Long) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun LongArray.contains(element: Long): Boolean = asList().contains(element)

@get:GoIntrinsic("len(\$0) - 1")
public val FloatArray.lastIndex: Int get() = size - 1
public inline fun FloatArray.any(): Boolean = size > 0
public inline fun FloatArray.none(): Boolean = size == 0
public inline fun FloatArray.count(): Int = size
public inline fun FloatArray.any(predicate: (Float) -> Boolean): Boolean = asList().any(predicate)
public inline fun FloatArray.none(predicate: (Float) -> Boolean): Boolean = asList().none(predicate)
public inline fun FloatArray.all(predicate: (Float) -> Boolean): Boolean = asList().all(predicate)
public inline fun FloatArray.count(predicate: (Float) -> Boolean): Int = asList().count(predicate)
public inline fun FloatArray.forEach(action: (Float) -> Unit) = asList().forEach(action)
public inline fun FloatArray.forEachIndexed(action: (index: Int, Float) -> Unit) = asList().forEachIndexed(action)
public inline fun FloatArray.indexOfFirst(predicate: (Float) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun FloatArray.contains(element: Float): Boolean = asList().contains(element)

@get:GoIntrinsic("len(\$0) - 1")
public val DoubleArray.lastIndex: Int get() = size - 1
public inline fun DoubleArray.any(): Boolean = size > 0
public inline fun DoubleArray.none(): Boolean = size == 0
public inline fun DoubleArray.count(): Int = size
public inline fun DoubleArray.any(predicate: (Double) -> Boolean): Boolean = asList().any(predicate)
public inline fun DoubleArray.none(predicate: (Double) -> Boolean): Boolean = asList().none(predicate)
public inline fun DoubleArray.all(predicate: (Double) -> Boolean): Boolean = asList().all(predicate)
public inline fun DoubleArray.count(predicate: (Double) -> Boolean): Int = asList().count(predicate)
public inline fun DoubleArray.forEach(action: (Double) -> Unit) = asList().forEach(action)
public inline fun DoubleArray.forEachIndexed(action: (index: Int, Double) -> Unit) = asList().forEachIndexed(action)
public inline fun DoubleArray.indexOfFirst(predicate: (Double) -> Boolean): Int = asList().indexOfFirst(predicate)
public inline operator fun DoubleArray.contains(element: Double): Boolean = asList().contains(element)

@PublishedApi
internal inline fun checkFillRange(size:Int,from:Int,to:Int) {
    if (from>to) throw IllegalArgumentException("fromIndex exceeds toIndex")
    if (from<0 || to>size) throw IndexOutOfBoundsException()
}
