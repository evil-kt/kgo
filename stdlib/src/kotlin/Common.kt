@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin

import gokotlin.internal.GoIntrinsic
import kotlin.contracts.*

public inline fun Boolean.onTrue(action:()->Unit):Boolean {
    contract {
        callsInPlace(action, InvocationKind.AT_MOST_ONCE)
        (this@onTrue) holdsIn action
        returns(false) implies (!this@onTrue)
        returns(true) implies this@onTrue
    }
    if (this) action()
    return this
}
public inline fun Boolean.onFalse(action:()->Unit):Boolean {
    contract {
        callsInPlace(action, InvocationKind.AT_MOST_ONCE)
        (!this@onFalse) holdsIn action
        returns(false) implies (!this@onFalse)
        returns(true) implies this@onFalse
    }
    if (!this) action()
    return this
}
public inline fun <T> ifOrNull(condition: Boolean, block: () -> T): T? {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
        returnsNotNull() implies condition
        condition holdsIn block
    }
    return if (condition) block() else null
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CheckedChar(\$0)")
public fun Char(code:Int):Char
@GoIntrinsic("rune(\$0)")
public fun Char(code:UShort):Char
@GoIntrinsic("\$R{}")
public inline fun <reified T> emptyArray():Array<T>

public inline fun <R> suspend(noinline block:suspend ()->R):suspend ()->R = block

public inline fun <reified T:Enum<T>> enumValues():Array<T>
public inline fun <reified T:Enum<T>> enumValueOf(name:String):T

public inline fun <R,T:R> Result<T>.recoverCatching(transform:(exception:Throwable)->R):Result<R> {
    if (isSuccess) return resultSuccess(value)
    return try { resultSuccess(transform(failure)) } catch(t:Throwable) {resultFailure(t)}
}

// The extension permits infix notation on implementations of Comparable.
@Suppress("EXTENSION_SHADOWED_BY_MEMBER")
public inline infix fun <T> Comparable<T>.compareTo(other: T): Int = this.compareTo(other)
