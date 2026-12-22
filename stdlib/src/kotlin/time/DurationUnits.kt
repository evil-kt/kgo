@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.time

import gokotlin.internal.GoIntrinsic

internal const val NANOS_IN_MILLIS: Int = 1_000_000
internal const val MILLIS_IN_SECOND: Int = 1_000
internal const val MILLIS_IN_MINUTE: Int = 60_000
internal const val MILLIS_IN_HOUR: Int = 3_600_000
internal const val MILLIS_IN_DAY: Int = 86_400_000
internal const val MAX_MILLIS: Long = 4_611_686_018_427_387_903L
internal const val MAX_NANOS: Long = 4_611_686_018_426_999_999L

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DurationConvert(\$0, \$1, \$2)")
internal fun convertDurationUnit(value: Double, sourceUnit: DurationUnit, targetUnit: DurationUnit): Double

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DurationConvertLong(\$0, \$1, \$2)")
internal fun convertDurationUnit(value: Long, sourceUnit: DurationUnit, targetUnit: DurationUnit): Long

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DurationConvertWrapping(\$0, \$1, \$2)")
internal fun convertDurationUnitOverflow(value: Long, sourceUnit: DurationUnit, targetUnit: DurationUnit): Long
