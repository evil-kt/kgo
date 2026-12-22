// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

// Read-only collections (S2-03, ADR-0004): `List<E>` is a Go slice `[]E`, `Set<E>` is `map[E]struct{}`, `Map<K, V>` is `map[K]V`.
// Members are interface members, so they have no body; the Go form is the template of @GoIntrinsic (`$0` is the receiver).
// A member without @GoIntrinsic (`Map.get`, which returns `V?`) is an error at the call until nullable types exist (S3-09).

public interface Iterator<out T> {
    public operator fun hasNext(): Boolean
    public operator fun next(): T
}

@GoRuntime("Cursor")
public interface MutableIterator<out T>:Iterator<T>{
    @GoIntrinsic("\$0.HasNext()")
    public override fun hasNext():Boolean
    @GoIntrinsic("\$0.Next()")
    public override fun next():T
    @GoIntrinsic("\$0.Remove()")
    public fun remove()
}
@GoRuntime("Cursor")
public interface ListIterator<out T>:Iterator<T>{
    @GoIntrinsic("\$0.HasNext()")
    public override fun hasNext():Boolean
    @GoIntrinsic("\$0.Next()")
    public override fun next():T
    @GoIntrinsic("\$0.HasPrevious()")
    public fun hasPrevious():Boolean
    @GoIntrinsic("\$0.Previous()")
    public fun previous():T
    @GoIntrinsic("\$0.NextIndex()")
    public fun nextIndex():Int
    @GoIntrinsic("\$0.PreviousIndex()")
    public fun previousIndex():Int
}
@GoRuntime("Cursor")
public interface MutableListIterator<T>:ListIterator<T>,MutableIterator<T>{
    @GoIntrinsic("\$0.Set(\$1)")
    public fun set(element:T)
    @GoIntrinsic("\$0.Add(\$1)")
    public fun add(element:T)
}

public interface Iterable<out T> {
    public operator fun iterator(): Iterator<T>
}

// `for (x in it)` over an iterator (S3-19): an iterator is its own iterator, as in the Kotlin stdlib. The Go form is the receiver itself (no copy)
@GoIntrinsic("\$0")
public operator fun <T> Iterator<T>.iterator(): Iterator<T>

public interface MutableIterable<out T> : Iterable<T> {
    public override operator fun iterator():MutableIterator<T>
}

public interface Collection<out E> : Iterable<E> {
    public override operator fun iterator(): Iterator<E>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionContainsAll(\$0, \$1, false)")
    public fun containsAll(elements: Collection<@UnsafeVariance E>): Boolean

    @get:GoIntrinsic("len(\$0)")
    public val size: Int

    @GoIntrinsic("len(\$0) == 0")
    public fun isEmpty(): Boolean

    // P-176 (GK-043): the equality of `==`; `slices.Contains` (Go's `==`) only for elements whose `==` is `equals` (Int, String, an enum, ...)
    @GoIntrinsic("slices.Contains(\$0, \$1)", equalsTarget = "`github.com/evil-kt/kgo/rt`.ListContains(\$0, \$1)")
    public operator fun contains(element: @UnsafeVariance E): Boolean
}

public interface List<out E> : Collection<E> {
    @GoIntrinsic("\$0.SubList(\$1, \$2)")
    public fun subList(fromIndex: Int, toIndex: Int): List<E>

    public fun listIterator():ListIterator<E>
    public fun listIterator(index:Int):ListIterator<E>

    @GoIntrinsic("\$0[\$1]")
    public operator fun get(index: Int): E

    @GoIntrinsic("slices.Index(\$0, \$1)", equalsTarget = "`github.com/evil-kt/kgo/rt`.ListIndexOf(\$0, \$1)")
    public fun indexOf(element: @UnsafeVariance E): Int

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.LastIndex(\$0, \$1)", equalsTarget = "`github.com/evil-kt/kgo/rt`.ListLastIndexOf(\$0, \$1)")
    public fun lastIndexOf(element: @UnsafeVariance E): Int
}

/** True when every element of [elements] is in the list, by the equality of `==` (P-176). */
public inline fun <T> List<T>.containsAll(elements: List<T>): Boolean {
    for (x in elements) {
        if (!contains(x)) {
            return false
        }
    }
    return true
}

/** True when every element of the set [elements] is in the list (a `Set` is a Go map, not a slice, so it has its own form). */
public inline fun <T> List<T>.containsAll(elements: Set<T>): Boolean {
    for (x in elements) {
        if (!contains(x)) {
            return false
        }
    }
    return true
}

public interface Set<out E> : Collection<E> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.HasKey(\$0, \$1)")
    public override operator fun contains(element: @UnsafeVariance E): Boolean
}

public interface Map<K, out V> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapContainsValue(\$0, \$1, false)")
    public fun containsValue(value: @UnsafeVariance V): Boolean

    @get:GoIntrinsic("len(\$0)")
    public val size: Int

    @GoIntrinsic("len(\$0) == 0")
    public fun isEmpty(): Boolean

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.HasKey(\$0, \$1)")
    public fun containsKey(key: K): Boolean

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.GetOrDefault(\$0, \$1, \$2)")
    public fun getOrDefault(key: K, defaultValue: @UnsafeVariance V): V {
        val current = get(key)
        @Suppress("UNCHECKED_CAST")
        return if (current != null || containsKey(key)) current as V else defaultValue
    }

    // `m[k]` is `V?` (S3-09): the box of the value (`*int`) or nil, for a class reference the map's own value (nil when missing).
    // The loop `for ((k, v) in m)` is compiled by the for-loop lowering.
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Lookup(\$0, \$1)", refTarget = "\$0[\$1]")
    public operator fun get(key: K): V?

    /** A live view of the keys, iterated in map order. */
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.Keys(\$0)")
    public val keys: Set<K>

    /** A view of the values in iteration order. */
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.Values(\$0)")
    public val values: Collection<V>

    /** The entries in map order. */
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.Entries(\$0)")
    public val entries: Set<Entry<K, V>>

    // An entry obtained from a map can retain its owner. The copy()
    // extension is the explicit operation for obtaining a snapshot.
    public interface Entry<out K, out V> {
        @get:GoIntrinsic("\$0.Key")
        public val key: K

        @get:GoIntrinsic("\$0.Value")
        public val value: V
    }
}

/** The Go struct value `rt.IndexedValue[T]` (P-129): what `xs.withIndex()` of a list yields to `map { }` / `filter { }`. */
public class IndexedValue<out T> @GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexedValue[\$T0]{Index: \$0, Value: \$1}") public constructor(index:Int,value:T) {
    @get:GoIntrinsic("\$0.Index")
    public val index: Int

    @get:GoIntrinsic("\$0.Value")
    public val value: T

    @GoIntrinsic("\$0.Index")
    public operator fun component1(): Int

    @GoIntrinsic("\$0.Value")
    public operator fun component2(): T

    public inline fun copy(index: Int = this.index, value: @UnsafeVariance T = this.value): IndexedValue<T> =
        IndexedValue(index, value)
}

/** Creates a fresh indexed iterator for each traversal of the underlying collection. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexIterable[\$T0](\$0)")
public fun <T> Iterable<T>.withIndex(): Iterable<IndexedValue<T>>

/** Only meaningful as the source of a `for` loop (`for (i in xs.indices)`) or as a range. */
public inline val Collection<*>.indices: kotlin.ranges.IntRange
    get() = 0..size - 1

@get:GoIntrinsic("len(\$0) - 1")
public val Collection<*>.lastIndex: Int
    get() = size - 1

/** Only meaningful as the source of a `for` loop: `for ((k, v) in map)`. */
@GoIntrinsic("\$0.Iterator()")
public operator fun <K, V> Map<out K, V>.iterator(): Iterator<Map.Entry<K, V>>

public abstract class BooleanIterator : Iterator<Boolean> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Boolean
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextBoolean(): Boolean
}
public abstract class CharIterator : Iterator<Char> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Char
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextChar(): Char
}
public abstract class ByteIterator : Iterator<Byte> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Byte
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextByte(): Byte
}
public abstract class ShortIterator : Iterator<Short> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Short
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextShort(): Short
}
public abstract class IntIterator : Iterator<Int> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Int
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextInt(): Int
}
public abstract class LongIterator : Iterator<Long> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Long
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextLong(): Long
}
public abstract class FloatIterator : Iterator<Float> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Float
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextFloat(): Float
}
public abstract class DoubleIterator : Iterator<Double> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): Double
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextDouble(): Double
}
public abstract class UByteIterator : Iterator<UByte> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): UByte
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextUByte(): UByte
}
public abstract class UShortIterator : Iterator<UShort> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): UShort
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextUShort(): UShort
}
public abstract class UIntIterator : Iterator<UInt> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): UInt
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextUInt(): UInt
}
public abstract class ULongIterator : Iterator<ULong> {
    @GoIntrinsic("\$0.HasNext()")
    public abstract override operator fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override operator fun next(): ULong
    @GoIntrinsic("\$0.Next()")
    public abstract fun nextULong(): ULong
}
