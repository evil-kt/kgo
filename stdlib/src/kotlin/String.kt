// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")

package kotlin

import gokotlin.internal.GoIntrinsic

public interface CharSequence {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.CharLength(\$0)")
    public val length: Int
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CharAt(\$0, \$1)")
    public operator fun get(index: Int): Char
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CharSubSequence(\$0, \$1, \$2)")
    public fun subSequence(startIndex: Int, endIndex: Int): CharSequence
}

public class String : CharSequence, Comparable<String> {
    public companion object {
        @get:GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IgnoreCaseOrder()")
        public val CASE_INSENSITIVE_ORDER:Comparator<String>
    }
    public operator fun plus(other: Any?): String
    public override fun compareTo(other: String): Int

    // Both length and indexing use UTF-16 code units.
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TextSize(\$0)")
    public override val length: Int

    @GoIntrinsic("len(\$0) == 0")
    public fun isEmpty(): Boolean

    @GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UnitAt(\$0, \$1)")
    public override operator fun get(index: Int): Char
    @GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Substring(\$0, \$1, \$2)")
    public override fun subSequence(startIndex: Int, endIndex: Int): CharSequence
}
