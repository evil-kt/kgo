@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT")
package kotlin.go

import gokotlin.internal.GoIntrinsic

/**
 * A native Go slice. Copying it copies the header and shares the elements.
 * A nil slice is an empty, non-null List. [isNil] preserves the Go distinction.
 *
 * The type parameter is invariant because [set] can replace a slot. Upcast
 * to List for covariant reads. A slice never implements MutableList.
 */
public class GoSlice<T> private constructor() : List<T>, RandomAccess {
    public override val size: Int
    public val capacity: Int
    public val isNil: Boolean

    public override operator fun get(index: Int): T
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceSet(\$0, \$1, \$2)", statement = true)
    public operator fun set(index: Int, value: T)

    /** Returns the new header. The receiver's length does not change. */
    public fun append(value: T): GoSlice<T>

    /** Go s[low:high]. The exclusive upper bound may extend to capacity. */
    public fun window(low: Int, high: Int): GoSlice<T>

    public override fun equals(other: Any?): Boolean
    public override fun hashCode(): Int
    public override fun toString(): String
    public override fun isEmpty(): Boolean
    public override operator fun contains(element: T): Boolean
    public override fun containsAll(elements: Collection<T>): Boolean
    public override fun indexOf(element: T): Int
    public override fun lastIndexOf(element: T): Int
    public override fun subList(fromIndex: Int, toIndex: Int): List<T>
    public override operator fun iterator(): Iterator<T>
    public override fun listIterator(): ListIterator<T>
    public override fun listIterator(index: Int): ListIterator<T>
}

@GoIntrinsic("\$R{\$0}")
public fun <T> goSliceOf(vararg elements: T): GoSlice<T>

@GoIntrinsic("\$R{}")
public fun <T> emptyGoSlice(): GoSlice<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Zero[\$R]()")
public fun <T> nilGoSlice(): GoSlice<T>

/** Empty non-nil slice with space for [capacity] elements. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.GoSliceWithCapacity[\$T0](\$0)")
public fun <T> goSliceWithCapacity(capacity: Int): GoSlice<T>

/** Return an independent copy, including when this list is already a slice. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CopyGoSlice[\$T0](\$0)")
public fun <T> List<T>.toGoSlice(): GoSlice<T>

@GoIntrinsic("\$0")
public fun <T> Array<T>.asGoSlice(): GoSlice<T>

/** A live reference array view, including an empty array for nil. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SliceArrayElements(\$0)")
public fun <T> GoSlice<T>.asArray(): Array<T>

/** View the same bytes using Go's unsigned byte or Kotlin's signed Byte. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Bytes(\$0)")
public fun ByteArray.asGoSlice(): GoSlice<UByte>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Int8s(\$0)")
public fun GoSlice<UByte>.asByteArray(): ByteArray
@GoIntrinsic("\$0")
public fun BooleanArray.asGoSlice(): GoSlice<Boolean>
@GoIntrinsic("\$0")
public fun ShortArray.asGoSlice(): GoSlice<Short>
@GoIntrinsic("\$0")
public fun IntArray.asGoSlice(): GoSlice<Int>
@GoIntrinsic("\$0")
public fun LongArray.asGoSlice(): GoSlice<Long>
@GoIntrinsic("\$0")
public fun FloatArray.asGoSlice(): GoSlice<Float>
@GoIntrinsic("\$0")
public fun DoubleArray.asGoSlice(): GoSlice<Double>
@GoIntrinsic("\$0")
public fun CharArray.asGoSlice(): GoSlice<Char>
@GoIntrinsic("\$0")
public fun UByteArray.asGoSlice(): GoSlice<UByte>
@GoIntrinsic("\$0")
public fun UShortArray.asGoSlice(): GoSlice<UShort>
@GoIntrinsic("\$0")
public fun UIntArray.asGoSlice(): GoSlice<UInt>
@GoIntrinsic("\$0")
public fun ULongArray.asGoSlice(): GoSlice<ULong>

// The Go storage widths can differ from Kotlin's scalar transport types.
// A width change at the slice boundary would silently detach writes.
public class GoInt32 private constructor() {
    @GoIntrinsic("int(\$0)")
    public fun toInt(): Int
}
public class GoUInt32 private constructor() {
    @GoIntrinsic("uint(\$0)")
    public fun toUInt(): UInt
}
public class GoUintptr private constructor() {
    @GoIntrinsic("uint64(\$0)")
    public fun toULong(): ULong
}
@GoIntrinsic("int32(\$0)")
public fun Int.toGoInt32(): GoInt32
@GoIntrinsic("uint32(\$0)")
public fun UInt.toGoUInt32(): GoUInt32
@GoIntrinsic("uintptr(\$0)")
public fun ULong.toGoUintptr(): GoUintptr
