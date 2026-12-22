@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED","NOTHING_TO_INLINE")
package kotlin.text.unicode
import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.ranges.*
import kotlin.random.Random

@GoRuntime("PointProgression")
public open class CodePointProgression protected constructor(): Iterable<CodePoint>{
    @get:GoIntrinsic("\$0.First")
    public val first:CodePoint
    @get:GoIntrinsic("\$0.Last")
    public val last:CodePoint
    @get:GoIntrinsic("\$0.Stride")
    public val step:Int
    @GoIntrinsic("\$0.Iterator()")
    public override fun iterator():CodePointIterator
    @GoIntrinsic("\$0.Empty()")
    public open fun isEmpty():Boolean
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.HashCode()")
    public override fun hashCode():Int
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
    public companion object {
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.PointProgressionFrom(\$0,\$1,\$2)")
        public fun fromClosedRange(rangeStart:CodePoint,rangeEnd:CodePoint,step:Int):CodePointProgression
    }
}

@GoRuntime("PointProgression")
public class CodePointRange : CodePointProgression, ClosedRange<CodePoint>,OpenEndRange<CodePoint> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewPointRange(\$0,\$1)")
    public constructor(start:CodePoint,endInclusive:CodePoint):super()
    @get:GoIntrinsic("\$0.First")
    public override val start:CodePoint
    @get:GoIntrinsic("\$0.Last")
    public override val endInclusive:CodePoint
    @get:GoIntrinsic("\$0.Exclusive()")
    public override val endExclusive:CodePoint
    @GoIntrinsic("\$0.Contains(\$1)")
    public override operator fun contains(value:CodePoint):Boolean
    @GoIntrinsic("\$0.Empty()")
    public override fun isEmpty():Boolean
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
    public companion object {
        @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewPointRange(1114111,0)")
        public val EMPTY:CodePointRange
    }
}
public inline infix fun CodePoint.until(to:CodePoint):CodePointRange = this..<to
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.PointProgressionFrom(\$0,\$1,-1)")
public infix fun CodePoint.downTo(to:CodePoint):CodePointProgression
@GoIntrinsic("\$0.Step(\$1)")
public infix fun CodePointProgression.step(step:Int):CodePointProgression
public inline operator fun CodePointRange.contains(value:Char):Boolean = contains(value.toCodePoint())
public inline operator fun CodePointRange.contains(element:CodePoint?):Boolean = element!=null && contains(element)
@GoIntrinsic("\$0.Random(\$1)")
public fun CodePointRange.random(random:Random):CodePoint
public inline fun CodePointRange.random():CodePoint = random(Random.Default)
public inline fun CodePointRange.randomOrNull(random:Random):CodePoint? = if (isEmpty()) null else random(random)
public inline fun CodePointRange.randomOrNull():CodePoint? = randomOrNull(Random.Default)
