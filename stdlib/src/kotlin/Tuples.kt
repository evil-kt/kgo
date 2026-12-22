// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin

import gokotlin.internal.GoIntrinsic

// Pair and Triple (S2-08, ADR-0007): the Go structs `rt.Pair[A, B]` and `rt.Triple[A, B, C]` of rt/tuples.go, used through a pointer. They are
// declared here as plain classes (not `data`, whose synthesised members would have no Go form) with the members of a data class as intrinsics.
// copy belongs to the class so named calls and callable references use the original type parameters.

public class Pair<out A, out B> @GoIntrinsic("&`github.com/evil-kt/kgo/rt`.Pair[\$T0, \$T1]{First: \$0, Second: \$1}") public constructor(first: A, second: B) {
    @get:GoIntrinsic("\$0.First")
    public val first: A

    @get:GoIntrinsic("\$0.Second")
    public val second: B

    @GoIntrinsic("\$0.First")
    public operator fun component1(): A

    @GoIntrinsic("\$0.Second")
    public operator fun component2(): B

    public inline fun copy(first: @UnsafeVariance A = this.first, second: @UnsafeVariance B = this.second): Pair<A, B> =
        Pair(first, second)

    @GoIntrinsic("\$0.String()")
    public override fun toString(): String
}

public class Triple<out A, out B, out C> @GoIntrinsic("&`github.com/evil-kt/kgo/rt`.Triple[\$T0, \$T1, \$T2]{First: \$0, Second: \$1, Third: \$2}") public constructor(first: A, second: B, third: C) {
    @get:GoIntrinsic("\$0.First")
    public val first: A

    @get:GoIntrinsic("\$0.Second")
    public val second: B

    @get:GoIntrinsic("\$0.Third")
    public val third: C

    @GoIntrinsic("\$0.First")
    public operator fun component1(): A

    @GoIntrinsic("\$0.Second")
    public operator fun component2(): B

    @GoIntrinsic("\$0.Third")
    public operator fun component3(): C

    public inline fun copy(first: @UnsafeVariance A = this.first, second: @UnsafeVariance B = this.second, third: @UnsafeVariance C = this.third): Triple<A, B, C> =
        Triple(first, second, third)

    @GoIntrinsic("\$0.String()")
    public override fun toString(): String
}

/** `a to b`: the Pair `(a, b)`. Inside `mapOf(...)` it is read as the entry `a: b` without a Pair (S2-03). */
@GoIntrinsic("&`github.com/evil-kt/kgo/rt`.Pair[\$T0, \$T1]{First: \$0, Second: \$1}")
public infix fun <A, B> A.to(that: B): Pair<A, B>

public inline fun <T> Pair<T, T>.toList(): List<T> = listOf(first, second)

public inline fun <T> Triple<T, T, T>.toList(): List<T> = listOf(first, second, third)
