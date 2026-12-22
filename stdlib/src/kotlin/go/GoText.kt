// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.go

import gokotlin.internal.GoIntrinsic

/** Unicode code points as Go decodes them. Kotlin Char only holds a UTF-16 code unit. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.RuneCodes(\$0)")
public fun String.runes(): List<Int>

@GoIntrinsic("`unicode/utf8`.RuneCountInString(\$0)")
public fun String.runeCount(): Int

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Bytes(\$0)")
public fun String.bytes(): List<Byte>

/**
 * The UTF-8 bytes of the string as a [ByteArray] **without a copy** (P-333, MK-01, ADR-0053): Go's `unsafe.Slice(unsafe.StringData(s), len(s))`. The bytes are the memory
 * of the string, which is read-only (a literal lives in read-only data): **never write to the array**, and do not hand it to code that does. Read-only uses (`bytes.equal`,
 * a parser reading `source[i]`, `w.write(s.unsafeBytes())`) save the copy of [encodeToByteArray]. Not Kotlin.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.UnsafeBytes(\$0)")
public fun String.unsafeBytes(): ByteArray
