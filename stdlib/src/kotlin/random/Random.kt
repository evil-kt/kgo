@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.random
import gokotlin.internal.GoIntrinsic

public abstract class Random {
    public companion object Default : Random() {
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.DefaultRandom.NextBits(\$0)")
        public override fun nextBits(bitCount: Int): Int
    }
    @GoIntrinsic("\$0.NextBits(\$1)")
    public abstract fun nextBits(bitCount: Int): Int
    @GoIntrinsic("\$0.NextInt()")
    public fun nextInt(): Int
    @GoIntrinsic("\$0.IntRange(0, \$1)")
    public fun nextInt(until: Int): Int
    @GoIntrinsic("\$0.IntRange(\$1, \$2)")
    public fun nextInt(from: Int, until: Int): Int
    @GoIntrinsic("\$0.NextLong()")
    public fun nextLong(): Long
    @GoIntrinsic("\$0.LongRange(0, \$1)")
    public fun nextLong(until: Long): Long
    @GoIntrinsic("\$0.LongRange(\$1, \$2)")
    public fun nextLong(from: Long, until: Long): Long
    @GoIntrinsic("\$0.NextFloat()")
    public fun nextFloat(): Float
    @GoIntrinsic("\$0.NextDouble()")
    public fun nextDouble(): Double
    @GoIntrinsic("\$0.DoubleRange(0.0, \$1)")
    public fun nextDouble(until: Double): Double
    @GoIntrinsic("\$0.DoubleRange(\$1, \$2)")
    public fun nextDouble(from: Double, until: Double): Double
    @GoIntrinsic("\$0.NextBoolean()")
    public fun nextBoolean(): Boolean
    @GoIntrinsic("\$0.NextBytes(\$1)")
    public fun nextBytes(size: Int): ByteArray
    @GoIntrinsic("\$0.AllBytes(\$1)")
    public fun nextBytes(array: ByteArray): ByteArray
    @GoIntrinsic("\$0.Bytes(\$1, \$2, \$3)")
    public fun nextBytes(array: ByteArray, fromIndex: Int = 0, toIndex: Int = array.size): ByteArray
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeedRandom(int64(\$0))")
public fun Random(seed: Int): Random
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeedRandom(\$0)")
public fun Random(seed: Long): Random
