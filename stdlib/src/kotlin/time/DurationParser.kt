@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT")
package kotlin.time

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("DurationInteger", pointer = false)
internal class LongParser private constructor() {
    @GoIntrinsic("\$0.Parse(\$1, \$2, \$3)")
    fun parse(input: String, startIndex: Int, onParsed: (Int, Int, Boolean) -> Unit): Long
    companion object {
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.DurationPlainInteger)")
        val default: LongParser
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.DurationISOInteger)")
        val iso: LongParser
    }
}

internal class FractionalParser private constructor() {
    companion object {
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ParseDurationFraction(\$0, \$1, \$2)")
        fun parse(input: String, startIndex: Int, onParsed: (Int) -> Unit): Long
    }
}
