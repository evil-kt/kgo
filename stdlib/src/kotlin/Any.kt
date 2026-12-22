// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")

package kotlin

public open class Any @gokotlin.internal.GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewAny()") constructor() {
    public open operator fun equals(other: Any?): Boolean
    public open fun hashCode(): Int
    public open fun toString(): String
}

@gokotlin.internal.GoIntrinsic("`github.com/evil-kt/kgo/rt`.ToString(\$0)")
public fun Any?.toString():String

public inline fun Any?.hashCode():Int = if (this==null) 0 else this.hashCode()
public inline operator fun String?.plus(other:Any?):String = this.toString()+other.toString()
