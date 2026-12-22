@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.random

import gokotlin.internal.GoIntrinsic
import kotlin.ranges.*

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SampleRange(\$0,\$1)")
public fun Random.nextInt(range: IntRange):Int
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SampleRange(\$0,\$1)")
public fun Random.nextLong(range: LongRange):Long
public inline fun Random.nextUInt():UInt = nextInt().toUInt()
@GoIntrinsic("\$0.UIntRange(0,\$1)")
public fun Random.nextUInt(until:UInt):UInt
@GoIntrinsic("\$0.UIntRange(\$1,\$2)")
public fun Random.nextUInt(from:UInt,until:UInt):UInt
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SampleRange(\$0,\$1)")
public fun Random.nextUInt(range:UIntRange):UInt
public inline fun Random.nextULong():ULong = nextLong().toULong()
@GoIntrinsic("\$0.ULongRange(0,\$1)")
public fun Random.nextULong(until:ULong):ULong
@GoIntrinsic("\$0.ULongRange(\$1,\$2)")
public fun Random.nextULong(from:ULong,until:ULong):ULong
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SampleRange(\$0,\$1)")
public fun Random.nextULong(range:ULongRange):ULong
public inline fun Random.nextUBytes(size:Int):UByteArray = nextBytes(size).asUByteArray()
public inline fun Random.nextUBytes(array:UByteArray):UByteArray = nextUBytes(array, 0, array.size)
public inline fun Random.nextUBytes(array:UByteArray,fromIndex:Int=0,toIndex:Int=array.size):UByteArray {
    nextBytes(array.asByteArray(),fromIndex,toIndex)
    return array
}
