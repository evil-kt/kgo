@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "NOTHING_TO_INLINE")

package kotlin.text

import gokotlin.internal.GoIntrinsic

/** Walk UTF-16 code units, including isolated surrogate halves. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ArrayIterator(`github.com/evil-kt/kgo/rt`.StringUnits(\$0))")
public operator fun CharSequence.iterator(): kotlin.collections.CharIterator

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Uppercase(\$0)")
public fun String.uppercase(): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Lowercase(\$0)")
public fun String.lowercase(): String

public inline val String.Companion.CASE_INSENSITIVE_ORDER: Comparator<String>
    get() = this.CASE_INSENSITIVE_ORDER

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Substring(\$0, \$1, \$2)")
@Deprecated("Use startIndex and endIndex", level = DeprecationLevel.ERROR)
public fun String.subSequence(start: Int, end: Int): CharSequence
