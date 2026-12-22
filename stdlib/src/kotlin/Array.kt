// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin

import gokotlin.internal.GoIntrinsic
import kotlin.collections.*

// Arrays are Go slices (S1-06): `Array<T>` is `[]T`, `IntArray` is `[]int`. S2-03 adds `iterator()` (only a `for` loop uses it, the
// loop lowering turns it into `for _, x := range a`), `indices` and the sized constructors `IntArray(n)`. P-10 adds the constructors with an
// initializer (`Array(n) { }`, `IntArray(n) { }`: inline functions of the same name), `arrayOfNulls`, `copyOf`, `copyOfRange`, `fill`,
// `contentEquals`, `contentToString` and `toList` (Q69); the rest of the array API is Q53.

public class Array<T> private constructor() {
    public val size: Int
    public operator fun get(index: Int): T
    public operator fun set(index: Int, value: T)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): Iterator<T>
}

public class BooleanArray {
    public val size: Int
    public operator fun get(index: Int): Boolean
    public operator fun set(index: Int, value: Boolean)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): BooleanIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public class CharArray {
    public val size: Int
    public operator fun get(index: Int): Char
    public operator fun set(index: Int, value: Char)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): CharIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public class ByteArray {
    public val size: Int
    public operator fun get(index: Int): Byte
    public operator fun set(index: Int, value: Byte)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): ByteIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public class ShortArray {
    public val size: Int
    public operator fun get(index: Int): Short
    public operator fun set(index: Int, value: Short)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): ShortIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public class IntArray {
    public val size: Int
    public operator fun get(index: Int): Int
    public operator fun set(index: Int, value: Int)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): IntIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public class LongArray {
    public val size: Int
    public operator fun get(index: Int): Long
    public operator fun set(index: Int, value: Long)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): LongIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public class FloatArray {
    public val size: Int
    public operator fun get(index: Int): Float
    public operator fun set(index: Int, value: Float)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): FloatIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public class DoubleArray {
    public val size: Int
    public operator fun get(index: Int): Double
    public operator fun set(index: Int, value: Double)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(\$0)")
    public operator fun iterator(): DoubleIterator
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
    public constructor(size: Int)
}

public fun <T> arrayOf(vararg elements: T): Array<T>
public fun booleanArrayOf(vararg elements: Boolean): BooleanArray
public fun charArrayOf(vararg elements: Char): CharArray
public fun byteArrayOf(vararg elements: Byte): ByteArray
public fun shortArrayOf(vararg elements: Short): ShortArray
public fun intArrayOf(vararg elements: Int): IntArray
public fun longArrayOf(vararg elements: Long): LongArray
public fun floatArrayOf(vararg elements: Float): FloatArray
public fun doubleArrayOf(vararg elements: Double): DoubleArray
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
public fun <T> arrayOfNulls(size: Int): Array<T?>

// ------------------------------------------------------------ the array API (P-10, Q69)
// An array is a Go slice, so the copies are `append($R{}, xs...)` and the elements of a list made of an array are a copy (`toList`), as in Kotlin. Not `slices.Clone`:
// the copy of a nil Go slice (an empty array or list from Go) must be empty and non-nil, as every collection the program makes (ADR-0019, P-204).
// Generated once from a table per element type; edit by hand from here on.

/** `Array(size) { index -> element }`: the array of the elements the lambda makes (the function of the same name as the class, as in Kotlin's `List(n) { }`). */
public inline fun <T> Array(size: Int, init: (Int) -> T): Array<T> {
    val result = newArray<T>(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

/** An array of [size] zero values (`make([]T, size)`): the helper of `Array(size) { }`; for `T` without a Go zero value use `arrayOfNulls`. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.AllocateArray[\$R](\$0)")
public fun <T> newArray(size: Int): Array<T>

public inline fun BooleanArray(size: Int, init: (Int) -> Boolean): BooleanArray {
    val result = BooleanArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

public inline fun CharArray(size: Int, init: (Int) -> Char): CharArray {
    val result = CharArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

public inline fun ByteArray(size: Int, init: (Int) -> Byte): ByteArray {
    val result = ByteArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

public inline fun ShortArray(size: Int, init: (Int) -> Short): ShortArray {
    val result = ShortArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

public inline fun IntArray(size: Int, init: (Int) -> Int): IntArray {
    val result = IntArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

public inline fun LongArray(size: Int, init: (Int) -> Long): LongArray {
    val result = LongArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

public inline fun FloatArray(size: Int, init: (Int) -> Float): FloatArray {
    val result = FloatArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}

public inline fun DoubleArray(size: Int, init: (Int) -> Double): DoubleArray {
    val result = DoubleArray(size)
    for (i in 0 until size) result[i] = init(i)
    return result
}
