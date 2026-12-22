@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin.uuid

import kotlin.contracts.*
import gokotlin.internal.GoRuntime
import gokotlin.internal.GoIntrinsic

@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
public annotation class ExperimentalUuidApi

@GoRuntime("Uuid")
public class Uuid private constructor() : Comparable<Uuid> {
    @GoIntrinsic("\$0.High()")
    public fun highBits(): ULong
    @GoIntrinsic("\$0.Low()")
    public fun lowBits(): ULong
    @get:GoIntrinsic("int64(\$0.High())")
    internal val mostSignificantBits: Long
    @get:GoIntrinsic("int64(\$0.Low())")
    internal val leastSignificantBits: Long
    public inline fun <T> toLongs(action: (mostSignificantBits:Long, leastSignificantBits:Long)->T):T {
        contract { callsInPlace(action, InvocationKind.EXACTLY_ONCE) }
        return action(highBits().toLong(),lowBits().toLong())
    }

    public inline fun <T> toULongs(action: (mostSignificantBits:ULong, leastSignificantBits:ULong)->T):T {
        contract { callsInPlace(action, InvocationKind.EXACTLY_ONCE) }
        return action(highBits(),lowBits())
    }

    @GoIntrinsic("\$0.String()")
    public override fun toString():String
    @GoIntrinsic("\$0.String()")
    public fun toHexDashString():String
    @GoIntrinsic("\$0.Hex()")
    public fun toHexString():String
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.Int8s(\$0.ByteArray())")
    public fun toByteArray():ByteArray
    @GoIntrinsic("\$0.ByteArray()")
    public fun toUByteArray():UByteArray
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.CompareTo(\$1)")
    public override fun compareTo(other:Uuid):Int
    @GoIntrinsic("\$0.HashCode()")
    public override fun hashCode():Int

    @GoRuntime("UuidCompanion", singleton="UuidFactory")
    public companion object {
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.NilUuid)")
        public val NIL:Uuid
        public const val SIZE_BYTES:Int=16
        public const val SIZE_BITS:Int=128
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDFromLongs(\$0, \$1)")
        public fun fromLongs(mostSignificantBits:Long, leastSignificantBits:Long):Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDFromUnsigned(\$0, \$1)")
        public fun fromULongs(mostSignificantBits:ULong, leastSignificantBits:ULong):Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDFromSignedBytes(\$0)")
        public fun fromByteArray(byteArray:ByteArray):Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDFromBytes(\$0)")
        public fun fromUByteArray(ubyteArray:UByteArray):Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseUUID(\$0, 0, true)")
        public fun parse(uuidString:String):Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseUUID(\$0, 0, false)")
        public fun parseOrNull(uuidString:String):Uuid?
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseUUID(\$0, 32, true)")
        public fun parseHex(hexString:String):Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseUUID(\$0, 32, false)")
        public fun parseHexOrNull(hexString:String):Uuid?
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseUUID(\$0, 36, true)")
        public fun parseHexDash(hexDashString:String):Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseUUID(\$0, 36, false)")
        public fun parseHexDashOrNull(hexDashString:String):Uuid?
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDv4()")
        public fun random():Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDv4()")
        public fun generateV4():Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDv7()")
        public fun generateV7():Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDv7WithClock(\$0)")
        internal fun generateV7(clock: kotlin.time.Clock): Uuid
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UUIDv7At(\$0.Millis())")
        public fun generateV7NonMonotonicAt(timestamp:kotlin.time.Instant):Uuid
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.UuidOrder)")
        public val LEXICAL_ORDER:Comparator<Uuid>
    }
}
