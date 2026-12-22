// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin

import gokotlin.internal.GoIntrinsic

// Every member here is bodyless: the backend emits the matching Go operator/conversion (see stdlib/README.md).
// Signatures follow Kotlin (Byte/Short arithmetic yields Int, mixed operands promote); the backend inserts the Go conversions.
// Generated once from a table; edit by hand from here on.

public class Boolean private constructor() : Comparable<Boolean> {
    public companion object {}
    public operator fun not(): Boolean
    public infix fun and(other: Boolean): Boolean
    public infix fun or(other: Boolean): Boolean
    public infix fun xor(other: Boolean): Boolean
    public override operator fun compareTo(other: Boolean): Int
}

public class Char private constructor() : Comparable<Char> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[rune, int](\$0, \$1)")
    public operator fun rangeTo(other: Char): kotlin.ranges.CharRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[rune, int](\$0, \$1)")
    public operator fun rangeUntil(other: Char): kotlin.ranges.CharRange
    public val code: Int
    @Deprecated("Use the UTF-16 code unit explicitly", ReplaceWith("this.code.toByte()"))
    public inline fun toByte(): Byte = code.toByte()
    public inline fun toChar(): Char = this
    @Deprecated("Use the UTF-16 code unit explicitly", ReplaceWith("this.code.toShort()"))
    public inline fun toShort(): Short = code.toShort()
    @Deprecated("Use the UTF-16 code unit explicitly", ReplaceWith("this.code"))
    public inline fun toInt(): Int = code
    @Deprecated("Use the UTF-16 code unit explicitly", ReplaceWith("this.code.toLong()"))
    public inline fun toLong(): Long = code.toLong()
    @Deprecated("Use the UTF-16 code unit explicitly", ReplaceWith("this.code.toFloat()"))
    public inline fun toFloat(): Float = code.toFloat()
    @Deprecated("Use the UTF-16 code unit explicitly", ReplaceWith("this.code.toDouble()"))
    public inline fun toDouble(): Double = code.toDouble()
    public operator fun plus(other: Int): Char
    public operator fun minus(other: Char): Int
    public operator fun minus(other: Int): Char
    public operator fun inc(): Char
    public operator fun dec(): Char
    public override operator fun compareTo(other: Char): Int

    public companion object {
        public const val MIN_VALUE: Char = '\u0000'
        public const val MAX_VALUE: Char = '\uFFFF'
        public const val SIZE_BITS: Int = 16
        public const val SIZE_BYTES: Int = 2
        public const val MIN_HIGH_SURROGATE: Char = '\uD800'
        public const val MAX_HIGH_SURROGATE: Char = '\uDBFF'
        public const val MIN_LOW_SURROGATE: Char = '\uDC00'
        public const val MAX_LOW_SURROGATE: Char = '\uDFFF'
        public const val MIN_SURROGATE: Char = '\uD800'
        public const val MAX_SURROGATE: Char = '\uDFFF'
    }
}

public class Byte private constructor() : Number(), Comparable<Byte> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Byte): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Byte): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Short): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Short): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Int): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Int): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeTo(other: Long): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeUntil(other: Long): kotlin.ranges.LongRange
    public override operator fun compareTo(other: Byte): Int
    public operator fun compareTo(other: Short): Int
    public operator fun compareTo(other: Int): Int
    public operator fun compareTo(other: Long): Int
    public operator fun compareTo(other: Float): Int
    public operator fun compareTo(other: Double): Int
    public operator fun plus(other: Byte): Int
    public operator fun plus(other: Short): Int
    public operator fun plus(other: Int): Int
    public operator fun plus(other: Long): Long
    public operator fun plus(other: Float): Float
    public operator fun plus(other: Double): Double
    public operator fun minus(other: Byte): Int
    public operator fun minus(other: Short): Int
    public operator fun minus(other: Int): Int
    public operator fun minus(other: Long): Long
    public operator fun minus(other: Float): Float
    public operator fun minus(other: Double): Double
    public operator fun times(other: Byte): Int
    public operator fun times(other: Short): Int
    public operator fun times(other: Int): Int
    public operator fun times(other: Long): Long
    public operator fun times(other: Float): Float
    public operator fun times(other: Double): Double
    public operator fun div(other: Byte): Int
    public operator fun div(other: Short): Int
    public operator fun div(other: Int): Int
    public operator fun div(other: Long): Long
    public operator fun div(other: Float): Float
    public operator fun div(other: Double): Double
    public operator fun rem(other: Byte): Int
    public operator fun rem(other: Short): Int
    public operator fun rem(other: Int): Int
    public operator fun rem(other: Long): Long
    public operator fun rem(other: Float): Float
    public operator fun rem(other: Double): Double
    public operator fun inc(): Byte
    public operator fun dec(): Byte
    public operator fun unaryPlus(): Int
    public operator fun unaryMinus(): Int
    public override fun toByte(): Byte
    public override fun toShort(): Short
    public override fun toInt(): Int
    public override fun toLong(): Long
    public override fun toFloat(): Float
    public override fun toDouble(): Double
    public fun toUByte(): UByte
    public fun toUShort(): UShort
    public fun toUInt(): UInt
    public fun toULong(): ULong

    public companion object {
        public const val MIN_VALUE: Byte = -128
        public const val MAX_VALUE: Byte = 127
        public const val SIZE_BYTES: Int = 1
        public const val SIZE_BITS: Int = 8
    }
}

public class Short private constructor() : Number(), Comparable<Short> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Byte): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Byte): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Short): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Short): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Int): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Int): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeTo(other: Long): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeUntil(other: Long): kotlin.ranges.LongRange
    public operator fun compareTo(other: Byte): Int
    public override operator fun compareTo(other: Short): Int
    public operator fun compareTo(other: Int): Int
    public operator fun compareTo(other: Long): Int
    public operator fun compareTo(other: Float): Int
    public operator fun compareTo(other: Double): Int
    public operator fun plus(other: Byte): Int
    public operator fun plus(other: Short): Int
    public operator fun plus(other: Int): Int
    public operator fun plus(other: Long): Long
    public operator fun plus(other: Float): Float
    public operator fun plus(other: Double): Double
    public operator fun minus(other: Byte): Int
    public operator fun minus(other: Short): Int
    public operator fun minus(other: Int): Int
    public operator fun minus(other: Long): Long
    public operator fun minus(other: Float): Float
    public operator fun minus(other: Double): Double
    public operator fun times(other: Byte): Int
    public operator fun times(other: Short): Int
    public operator fun times(other: Int): Int
    public operator fun times(other: Long): Long
    public operator fun times(other: Float): Float
    public operator fun times(other: Double): Double
    public operator fun div(other: Byte): Int
    public operator fun div(other: Short): Int
    public operator fun div(other: Int): Int
    public operator fun div(other: Long): Long
    public operator fun div(other: Float): Float
    public operator fun div(other: Double): Double
    public operator fun rem(other: Byte): Int
    public operator fun rem(other: Short): Int
    public operator fun rem(other: Int): Int
    public operator fun rem(other: Long): Long
    public operator fun rem(other: Float): Float
    public operator fun rem(other: Double): Double
    public operator fun inc(): Short
    public operator fun dec(): Short
    public operator fun unaryPlus(): Int
    public operator fun unaryMinus(): Int
    public override fun toByte(): Byte
    public override fun toShort(): Short
    public override fun toInt(): Int
    public override fun toLong(): Long
    public override fun toFloat(): Float
    public override fun toDouble(): Double
    public fun toUByte(): UByte
    public fun toUShort(): UShort
    public fun toUInt(): UInt
    public fun toULong(): ULong

    public companion object {
        public const val MIN_VALUE: Short = -32768
        public const val MAX_VALUE: Short = 32767
        public const val SIZE_BYTES: Int = 2
        public const val SIZE_BITS: Int = 16
    }
}

public class Int private constructor() : Number(), Comparable<Int> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Byte): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Byte): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int,int](int(\$0),int(\$1))")
    public operator fun rangeTo(other: Short): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int,int](int(\$0),int(\$1))")
    public operator fun rangeUntil(other: Short): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeTo(other: Long): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeUntil(other: Long): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int, int](\$0, \$1)")
    public operator fun rangeTo(other: Int): kotlin.ranges.IntRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int, int](\$0, \$1)")
    public operator fun rangeUntil(other: Int): kotlin.ranges.IntRange
    public operator fun compareTo(other: Byte): Int
    public operator fun compareTo(other: Short): Int
    public override operator fun compareTo(other: Int): Int
    public operator fun compareTo(other: Long): Int
    public operator fun compareTo(other: Float): Int
    public operator fun compareTo(other: Double): Int
    public operator fun plus(other: Byte): Int
    public operator fun plus(other: Short): Int
    public operator fun plus(other: Int): Int
    public operator fun plus(other: Long): Long
    public operator fun plus(other: Float): Float
    public operator fun plus(other: Double): Double
    public operator fun minus(other: Byte): Int
    public operator fun minus(other: Short): Int
    public operator fun minus(other: Int): Int
    public operator fun minus(other: Long): Long
    public operator fun minus(other: Float): Float
    public operator fun minus(other: Double): Double
    public operator fun times(other: Byte): Int
    public operator fun times(other: Short): Int
    public operator fun times(other: Int): Int
    public operator fun times(other: Long): Long
    public operator fun times(other: Float): Float
    public operator fun times(other: Double): Double
    public operator fun div(other: Byte): Int
    public operator fun div(other: Short): Int
    public operator fun div(other: Int): Int
    public operator fun div(other: Long): Long
    public operator fun div(other: Float): Float
    public operator fun div(other: Double): Double
    public operator fun rem(other: Byte): Int
    public operator fun rem(other: Short): Int
    public operator fun rem(other: Int): Int
    public operator fun rem(other: Long): Long
    public operator fun rem(other: Float): Float
    public operator fun rem(other: Double): Double
    public operator fun inc(): Int
    public operator fun dec(): Int
    public operator fun unaryPlus(): Int
    public operator fun unaryMinus(): Int
    public infix fun and(other: Int): Int
    public infix fun or(other: Int): Int
    public infix fun xor(other: Int): Int
    public fun inv(): Int
    public infix fun shl(bitCount: Int): Int
    public infix fun shr(bitCount: Int): Int
    public infix fun ushr(bitCount: Int): Int
    public override fun toByte(): Byte
    public override fun toShort(): Short
    public override fun toInt(): Int
    public override fun toLong(): Long
    public override fun toFloat(): Float
    public override fun toDouble(): Double
    public fun toUByte(): UByte
    public fun toUShort(): UShort
    public fun toUInt(): UInt
    public fun toULong(): ULong
    @Suppress("OVERRIDE_DEPRECATION")
    public override fun toChar(): Char

    public companion object {
        public const val MIN_VALUE: Int = gokotlin.internal.INT_MIN
        public const val MAX_VALUE: Int = gokotlin.internal.INT_MAX
        public const val SIZE_BYTES: Int = gokotlin.internal.INT_BYTES
        public const val SIZE_BITS: Int = gokotlin.internal.INT_BITS
    }
}

public class Long private constructor() : Number(), Comparable<Long> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeTo(other: Byte): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeUntil(other: Byte): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeTo(other: Short): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeUntil(other: Short): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeTo(other: Int): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int64,int64](int64(\$0),int64(\$1))")
    public operator fun rangeUntil(other: Int): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRange[int64, int64](\$0, \$1)")
    public operator fun rangeTo(other: Long): kotlin.ranges.LongRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Until[int64, int64](\$0, \$1)")
    public operator fun rangeUntil(other: Long): kotlin.ranges.LongRange
    public operator fun compareTo(other: Byte): Int
    public operator fun compareTo(other: Short): Int
    public operator fun compareTo(other: Int): Int
    public override operator fun compareTo(other: Long): Int
    public operator fun compareTo(other: Float): Int
    public operator fun compareTo(other: Double): Int
    public operator fun plus(other: Byte): Long
    public operator fun plus(other: Short): Long
    public operator fun plus(other: Int): Long
    public operator fun plus(other: Long): Long
    public operator fun plus(other: Float): Float
    public operator fun plus(other: Double): Double
    public operator fun minus(other: Byte): Long
    public operator fun minus(other: Short): Long
    public operator fun minus(other: Int): Long
    public operator fun minus(other: Long): Long
    public operator fun minus(other: Float): Float
    public operator fun minus(other: Double): Double
    public operator fun times(other: Byte): Long
    public operator fun times(other: Short): Long
    public operator fun times(other: Int): Long
    public operator fun times(other: Long): Long
    public operator fun times(other: Float): Float
    public operator fun times(other: Double): Double
    public operator fun div(other: Byte): Long
    public operator fun div(other: Short): Long
    public operator fun div(other: Int): Long
    public operator fun div(other: Long): Long
    public operator fun div(other: Float): Float
    public operator fun div(other: Double): Double
    public operator fun rem(other: Byte): Long
    public operator fun rem(other: Short): Long
    public operator fun rem(other: Int): Long
    public operator fun rem(other: Long): Long
    public operator fun rem(other: Float): Float
    public operator fun rem(other: Double): Double
    public operator fun inc(): Long
    public operator fun dec(): Long
    public operator fun unaryPlus(): Long
    public operator fun unaryMinus(): Long
    public infix fun and(other: Long): Long
    public infix fun or(other: Long): Long
    public infix fun xor(other: Long): Long
    public fun inv(): Long
    public infix fun shl(bitCount: Int): Long
    public infix fun shr(bitCount: Int): Long
    public infix fun ushr(bitCount: Int): Long
    public override fun toByte(): Byte
    public override fun toShort(): Short
    public override fun toInt(): Int
    public override fun toLong(): Long
    public override fun toFloat(): Float
    public override fun toDouble(): Double
    public fun toUByte(): UByte
    public fun toUShort(): UShort
    public fun toUInt(): UInt
    public fun toULong(): ULong

    public companion object {
        public const val MIN_VALUE: Long = -9223372036854775807L - 1L
        public const val MAX_VALUE: Long = 9223372036854775807L
        public const val SIZE_BYTES: Int = 8
        public const val SIZE_BITS: Int = 64
    }
}

public class Float private constructor() : Number(), Comparable<Float> {
    public operator fun compareTo(other: Byte): Int
    public operator fun compareTo(other: Short): Int
    public operator fun compareTo(other: Int): Int
    public operator fun compareTo(other: Long): Int
    public override operator fun compareTo(other: Float): Int
    public operator fun compareTo(other: Double): Int
    public operator fun plus(other: Byte): Float
    public operator fun plus(other: Short): Float
    public operator fun plus(other: Int): Float
    public operator fun plus(other: Long): Float
    public operator fun plus(other: Float): Float
    public operator fun plus(other: Double): Double
    public operator fun minus(other: Byte): Float
    public operator fun minus(other: Short): Float
    public operator fun minus(other: Int): Float
    public operator fun minus(other: Long): Float
    public operator fun minus(other: Float): Float
    public operator fun minus(other: Double): Double
    public operator fun times(other: Byte): Float
    public operator fun times(other: Short): Float
    public operator fun times(other: Int): Float
    public operator fun times(other: Long): Float
    public operator fun times(other: Float): Float
    public operator fun times(other: Double): Double
    public operator fun div(other: Byte): Float
    public operator fun div(other: Short): Float
    public operator fun div(other: Int): Float
    public operator fun div(other: Long): Float
    public operator fun div(other: Float): Float
    public operator fun div(other: Double): Double
    public operator fun rem(other: Byte): Float
    public operator fun rem(other: Short): Float
    public operator fun rem(other: Int): Float
    public operator fun rem(other: Long): Float
    public operator fun rem(other: Float): Float
    public operator fun rem(other: Double): Double
    public operator fun inc(): Float
    public operator fun dec(): Float
    public operator fun unaryPlus(): Float
    public operator fun unaryMinus(): Float
    public override fun toByte(): Byte
    public override fun toShort(): Short
    public override fun toInt(): Int
    public override fun toLong(): Long
    public override fun toFloat(): Float
    public override fun toDouble(): Double
    public fun toUByte(): UByte
    public fun toUShort(): UShort
    public fun toUInt(): UInt
    public fun toULong(): ULong

    @GoIntrinsic("math.IsNaN(float64(\$0))")
    public fun isNaN(): Boolean

    /** True for both infinities. */
    @GoIntrinsic("math.IsInf(float64(\$0), 0)")
    public fun isInfinite(): Boolean

    @GoIntrinsic("!math.IsNaN(float64(\$0)) && !math.IsInf(float64(\$0), 0)")
    public fun isFinite(): Boolean

    public companion object {
        public const val MAX_VALUE: Float = 3.4028235E38F
        public const val MIN_VALUE: Float = 1.4E-45F
        public const val SIZE_BYTES: Int = 4
        public const val SIZE_BITS: Int = 32
        @get:GoIntrinsic("math.Float32frombits(2143289344)")
        public val NaN: Float
        @get:GoIntrinsic("float32(math.Inf(1))")
        public val POSITIVE_INFINITY: Float
        @get:GoIntrinsic("float32(math.Inf(-1))")
        public val NEGATIVE_INFINITY: Float
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.FloatFromBits(\$0)")
        public fun fromBits(bits: Int): Float
    }
}

public class Double private constructor() : Number(), Comparable<Double> {
    public operator fun compareTo(other: Byte): Int
    public operator fun compareTo(other: Short): Int
    public operator fun compareTo(other: Int): Int
    public operator fun compareTo(other: Long): Int
    public operator fun compareTo(other: Float): Int
    public override operator fun compareTo(other: Double): Int
    public operator fun plus(other: Byte): Double
    public operator fun plus(other: Short): Double
    public operator fun plus(other: Int): Double
    public operator fun plus(other: Long): Double
    public operator fun plus(other: Float): Double
    public operator fun plus(other: Double): Double
    public operator fun minus(other: Byte): Double
    public operator fun minus(other: Short): Double
    public operator fun minus(other: Int): Double
    public operator fun minus(other: Long): Double
    public operator fun minus(other: Float): Double
    public operator fun minus(other: Double): Double
    public operator fun times(other: Byte): Double
    public operator fun times(other: Short): Double
    public operator fun times(other: Int): Double
    public operator fun times(other: Long): Double
    public operator fun times(other: Float): Double
    public operator fun times(other: Double): Double
    public operator fun div(other: Byte): Double
    public operator fun div(other: Short): Double
    public operator fun div(other: Int): Double
    public operator fun div(other: Long): Double
    public operator fun div(other: Float): Double
    public operator fun div(other: Double): Double
    public operator fun rem(other: Byte): Double
    public operator fun rem(other: Short): Double
    public operator fun rem(other: Int): Double
    public operator fun rem(other: Long): Double
    public operator fun rem(other: Float): Double
    public operator fun rem(other: Double): Double
    public operator fun inc(): Double
    public operator fun dec(): Double
    public operator fun unaryPlus(): Double
    public operator fun unaryMinus(): Double
    public override fun toByte(): Byte
    public override fun toShort(): Short
    public override fun toInt(): Int
    public override fun toLong(): Long
    public override fun toFloat(): Float
    public override fun toDouble(): Double
    public fun toUByte(): UByte
    public fun toUShort(): UShort
    public fun toUInt(): UInt
    public fun toULong(): ULong

    @GoIntrinsic("math.IsNaN(\$0)")
    public fun isNaN(): Boolean

    /** True for both infinities. */
    @GoIntrinsic("math.IsInf(\$0, 0)")
    public fun isInfinite(): Boolean

    @GoIntrinsic("!math.IsNaN(\$0) && !math.IsInf(\$0, 0)")
    public fun isFinite(): Boolean

    public companion object {
        public const val MAX_VALUE: Double = 1.7976931348623157E308
        public const val MIN_VALUE: Double = 4.9E-324
        public const val SIZE_BYTES: Int = 8
        public const val SIZE_BITS: Int = 64
        @get:GoIntrinsic("math.Float64frombits(9221120237041090560)")
        public val NaN: Double
        @get:GoIntrinsic("math.Inf(1)")
        public val POSITIVE_INFINITY: Double
        @get:GoIntrinsic("math.Inf(-1)")
        public val NEGATIVE_INFINITY: Double
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.DoubleFromBits(\$0)")
        public fun fromBits(bits: Long): Double
    }
}
