@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "NOTHING_TO_INLINE")

package kotlin.text

import gokotlin.internal.GoIntrinsic

// Bytes and strings (S5-07, P-166): a Go `[]byte` of a binding stub is a `ByteArray` (a `[]int8`, D3); a `List<Byte>` is the same Go slice.

/** UTF-8 conversion. Slice coordinates are UTF-16 units on text and bytes on byte arrays. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UTF8Bytes(\$0, false)")
public fun String.encodeToByteArray(): ByteArray
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UTF8Bytes(\$0, false)")
public fun String.toByteArray(): ByteArray
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UTF8Bytes(\$0, \$1)")
public fun String.encodeToByteArray(throwOnInvalidSequence: Boolean): ByteArray
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UTF8Slice(\$0, \$1, \$2, \$3)")
public fun String.encodeToByteArray(startIndex: Int = 0, endIndex: Int = length, throwOnInvalidSequence: Boolean = false): ByteArray
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UTF8Text(\$0, false)")
public fun ByteArray.decodeToString(): String
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UTF8Text(\$0, \$1)")
public fun ByteArray.decodeToString(throwOnInvalidSequence: Boolean): String
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.DecodeSlice(\$0, \$1, \$2, \$3)")
public fun ByteArray.decodeToString(startIndex: Int = 0, endIndex: Int = size, throwOnInvalidSequence: Boolean = false): String

/** The string that the bytes of the list spell: one conversion (`rt.DecodeToString`), no copy of the slice before it. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DecodeToString(\$0)")
public fun List<Byte>.decodeToString(): String
