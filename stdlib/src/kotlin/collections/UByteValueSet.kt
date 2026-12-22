@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("ByteValueSet")
internal class UByteValueSet @GoIntrinsic("new(`github.com/evil-kt/kgo/rt`.ByteValueSet)") constructor() {
    @GoIntrinsic("\$0.Add(\$1)")
    fun add(value: UByte): Boolean
}
