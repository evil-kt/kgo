// The original launcher still uses gokotlin's machine-word Int.
package gokotlin.internal

internal const val INT_MIN: Int = (-9223372036854775807L - 1L).toInt()
internal const val INT_MAX: Int = 9223372036854775807L.toInt()
internal const val INT_BYTES: Int = 8
internal const val INT_BITS: Int = 64
