@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT")
package kotlin.go

import gokotlin.internal.GoIntrinsic

/** Native Go complex64 and complex128 values keep their exact ABI, including in slices. */
public class GoComplex64 private constructor() {
    @get:GoIntrinsic("real(\$0)") public val real: Float
    @get:GoIntrinsic("imag(\$0)") public val imaginary: Float
    @GoIntrinsic("complex128(\$0)") public fun toComplex128(): GoComplex128
}

public class GoComplex128 private constructor() {
    @get:GoIntrinsic("real(\$0)") public val real: Double
    @get:GoIntrinsic("imag(\$0)") public val imaginary: Double
    @GoIntrinsic("complex64(\$0)") public fun toComplex64(): GoComplex64
}

@GoIntrinsic("complex(float32(\$0), float32(\$1))")
public fun complex64(real: Float, imaginary: Float): GoComplex64

@GoIntrinsic("complex(\$0, \$1)")
public fun complex128(real: Double, imaginary: Double): GoComplex128
