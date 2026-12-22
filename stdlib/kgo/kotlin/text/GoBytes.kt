@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlin.text

import kotlin.go.GoSlice
import kotlin.go.asByteArray

/** Decode native []byte without copying it to a signed buffer first. */
public inline fun GoSlice<UByte>.decodeToString(): String = asByteArray().decodeToString()
public inline fun GoSlice<UByte>.decodeToString(throwOnInvalidSequence: Boolean): String =
    asByteArray().decodeToString(throwOnInvalidSequence)
public inline fun GoSlice<UByte>.decodeToString(startIndex: Int = 0, endIndex: Int = size, throwOnInvalidSequence: Boolean = false): String =
    asByteArray().decodeToString(startIndex, endIndex, throwOnInvalidSequence)
