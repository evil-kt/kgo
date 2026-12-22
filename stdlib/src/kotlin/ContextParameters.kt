@file:Suppress("NOTHING_TO_INLINE")

package kotlin

import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.internal.NoInfer

// FIR resolves context requirements. Calls pass the selected objects as
// ordinary arguments in declaration order, including through suspend calls.
context(value: @NoInfer A)
public inline fun <A> contextOf(): @NoInfer A = value

public inline fun <T, R> context(with: T, block: context(T) () -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return block(with)
}

public inline fun <A, B, R> context(a: A, b: B, block: context(A, B) () -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return block(a, b)
}

public inline fun <A, B, C, R> context(a: A, b: B, c: C, block: context(A, B, C) () -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return block(a, b, c)
}

public inline fun <A, B, C, D, R> context(a: A, b: B, c: C, d: D, block: context(A, B, C, D) () -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return block(a, b, c, d)
}

public inline fun <A, B, C, D, E, R> context(a: A, b: B, c: C, d: D, e: E, block: context(A, B, C, D, E) () -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return block(a, b, c, d, e)
}

public inline fun <A, B, C, D, E, F, R> context(a: A, b: B, c: C, d: D, e: E, f: F, block: context(A, B, C, D, E, F) () -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return block(a, b, c, d, e, f)
}
