// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY")

package kotlin.text

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic
import kotlin.collections.panicEmptyCollection

// Public Kotlin offsets are UTF-16 code units. Explicit byte/rune views
// remain available to Go-facing callers.

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.UTF8Text(\$0, false)")
public fun String(bytes: ByteArray): String

/** Trims Kotlin's `isWhitespace` set (Q81, `rt/strutil.IsWhitespace`), not Go's `unicode.IsSpace`. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Trim(\$0)")
public fun String.trim(): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimStart(\$0)")
public fun String.trimStart(): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimEnd(\$0)")
public fun String.trimEnd(): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.SplitText(\$0, []string{\$1}, false, 0)")
public fun String.split(delimiter: String): List<String>

/**
 * Splits at every occurrence of one of [delimiters] (P-114, Q468): at each position the first delimiter of the list that matches there ends the piece, matches do not overlap, no
 * match is the string itself. An empty delimiter is ignored (Kotlin splits between every character for it).
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.SplitText(\$0, []string{\$1}, false, 0)")
public fun String.split(vararg delimiters: String): List<String>

/** As the `String` form, the delimiters are characters. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.SplitChars(\$0, []rune{\$1}, false, 0)")
public fun String.split(vararg delimiters: Char): List<String>

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimUnits(\$0, []rune{\$1}, false, true)")
public fun String.trimEnd(vararg chars: Char): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimUnits(\$0, []rune{\$1}, true, false)")
public fun String.trimStart(vararg chars: Char): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Find(\$0, \$1, \$2, false, false)")
public fun String.indexOf(string: String, startIndex: Int): Int

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.FindChar(\$0, \$1, \$2, false, false)")
public fun String.indexOf(char: Char, startIndex: Int): Int

/** The `Int` of the digits in base [radix] (2..36, else an `IllegalArgumentException`), a leading `-` or `+` allowed, or `null` (P-114, Q468). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.ParseInt[int](\$0, \$1, 32, false)")
public fun String.toIntOrNull(radix: Int): Int?

/** The digits of the number in base [radix] (2..36, else an `IllegalArgumentException`), lower case, `-` for a negative number (P-114, Q468). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.FormatRadix(int64(\$0), \$1)")
public fun Int.toString(radix: Int): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.FormatRadix(\$0, \$1)")
public fun Long.toString(radix: Int): String

/** Splits on `\r\n`, `\n` and `\r` as Kotlin does (Q81); a trailing line break gives a last empty line. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Lines(\$0)")
public fun String.lines(): List<String>

/**
 * Kotlin's `trimIndent` (P-301): drops a blank first and last line, removes the smallest indent of the non-blank lines from every line. A receiver that is a string constant
 * (a raw literal without templates) folds to the Go string constant at compile time; otherwise `strutil.TrimIndent` runs.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimIndent(\$0)")
public fun String.trimIndent(): String

/** As `trimIndent`, but the removed indent is replaced by [newIndent]. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.ReplaceIndent(\$0, \$1)")
public fun String.replaceIndent(newIndent: String = ""): String

/**
 * Drops a blank first and last line and, from every other line, the leading whitespace and the [marginPrefix] (a line without the prefix is kept as it is). A blank
 * [marginPrefix] throws an `IllegalArgumentException`. A constant receiver and prefix fold at compile time (P-301).
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimMargin(\$0, \$1)")
public fun String.trimMargin(marginPrefix: String = "|"): String

/** [indent] before every non-blank line; a blank line shorter than [indent] becomes [indent]. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.PrependIndent(\$0, \$1)")
public fun String.prependIndent(indent: String = "    "): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.MatchAt(\$0, \$1, 0, false)")
public fun String.startsWith(prefix: String): Boolean

/**
 * True when [prefix] starts at the byte index [startIndex] (P-257, ADR-0020). As in Kotlin a negative [startIndex] or one past the end is `false`, also for an empty
 * [prefix]; the end itself starts only the empty prefix. No `ignoreCase`. An rt call, not inline: the inline form needs a copy of the receiver per call (Go rejects a
 * constant slice bound out of range even behind the `&&` that guards it).
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.MatchAt(\$0, \$1, \$2, false)")
public fun String.startsWith(prefix: String, startIndex: Int): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Ends(\$0, \$1, false)")
public fun String.endsWith(suffix: String): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Find(\$0, \$1, 0, false, false) >= 0")
public operator fun String.contains(other: String): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.FindChar(\$0, \$1, 0, false, false) >= 0")
public operator fun String.contains(char: Char): Boolean

/** Replaces every occurrence of [oldValue] (no `ignoreCase`). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Replace(\$0, \$1, \$2, false, false)")
public fun String.replace(oldValue: String, newValue: String): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Substring(\$0, \$1, \$2)")
public fun String.substring(startIndex: Int, endIndex: Int): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Suffix(\$0, \$1)")
public fun String.substring(startIndex: Int): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Find(\$0, \$1, 0, false, false)")
public fun String.indexOf(string: String): Int

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.FindChar(\$0, \$1, 0, false, false)")
public fun String.indexOf(char: Char): Int

/** [n] copies; a negative [n] is a Go panic (Kotlin: IllegalArgumentException, S4). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Repeat(\$0, \$1)")
public fun String.repeat(n: Int): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsBlank(\$0)")
public fun String.isBlank(): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsNotBlank(\$0)")
public fun String.isNotBlank(): Boolean

@GoIntrinsic("len(\$0) != 0")
public fun String.isNotEmpty(): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.StringUnits(\$0)")
public fun String.toCharArray(): CharArray

@GoIntrinsic("[]rune(\$0)")
public fun String.runes(): List<Char>

@GoIntrinsic("`unicode/utf8`.RuneCountInString(\$0)")
public fun String.runeCount(): Int

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Bytes(\$0)")
public fun String.bytes(): List<Byte>

/** A decimal `Int`; a bad input throws Kotlin's `NumberFormatException` (S4-08). */
@GoIntrinsic("*`github.com/evil-kt/kgo/rt/strutil`.ParseInt[int](\$0, 10, 32, true)")
public fun String.toInt(): Int

/**
 * The `Int` of the digits in base [radix] (2..36, else an `IllegalArgumentException`), a leading `-` or `+` allowed; anything else throws Kotlin's `NumberFormatException`
 * (P-181). A string literal with a literal radix 2, 8, 10 or 16 folds to the Go constant in that base: `FileMode("600".toInt(8))` is `fs.FileMode(0o600)` (ADR-0049).
 */
@GoIntrinsic("*`github.com/evil-kt/kgo/rt/strutil`.ParseInt[int](\$0, \$1, 32, true)")
public fun String.toInt(radix: Int): Int

/** The decimal `Int` or `null` (a `*int`, S3-09). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.ParseInt[int](\$0, 10, 32, false)")
public fun String.toIntOrNull(): Int?

@GoIntrinsic("*`github.com/evil-kt/kgo/rt/strutil`.ParseInt[int64](\$0, 10, 64, true)")
public fun String.toLong(): Long

/** The decimal `Long`, a leading `-` or `+` allowed, or `null` (a `*int64`): also `null` beyond the `Long` range (P-231, GK-056). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.ParseInt[int64](\$0, 10, 64, false)")
public fun String.toLongOrNull(): Long?

/** The `Long` of the digits in base [radix] (2..36, else an `IllegalArgumentException`), a leading `-` or `+` allowed, or `null` (P-231). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.ParseInt[int64](\$0, \$1, 64, false)")
public fun String.toLongOrNull(radix: Int): Long?

/**
 * The decimal `ULong` (P-258): ASCII digits, a leading `+` allowed (not on its own), at most 2^64 - 1; anything else (`-`, `_`, a digit of another script) throws
 * Kotlin's `NumberFormatException` ("Invalid number format: '...'").
 */
@GoIntrinsic("*`github.com/evil-kt/kgo/rt/strutil`.ParseUint[uint64](\$0, 10, 64, true)")
public fun String.toULong(): ULong

/** As [toULong], `null` (a `*uint64`) instead of the exception, also beyond 2^64 - 1 (P-258). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.ParseUint[uint64](\$0, 10, 64, false)")
public fun String.toULongOrNull(): ULong?

@GoIntrinsic("*`github.com/evil-kt/kgo/rt/strutil`.ReadDouble(\$0, true)")
public fun String.toDouble(): Double

/** The number or `null` (a `*float64`, S3-09). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.ReadDouble(\$0, false)")
public fun String.toDoubleOrNull(): Double?

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Pad(\$0, \$1, \$2, true)")
public fun String.padStart(length: Int, padChar: Char = ' '): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Pad(\$0, \$1, \$2, false)")
public fun String.padEnd(length: Int, padChar: Char = ' '): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Reverse(\$0)")
public fun String.reversed(): String

/** The first code point; an empty string fails (Kotlin: NoSuchElementException, S4-02). */
public inline fun String.first(): Char {
    for (c in this) {
        return c
    }
    panicEmptyCollection("Char sequence is empty.")
}

/** The last code point; an empty string fails (Kotlin: NoSuchElementException, S4-02). */
public inline fun String.last(): Char {
    if (isEmpty()) {
        panicEmptyCollection("Char sequence is empty.")
    }
    var result = ' '
    for (c in this) {
        result = c
    }
    return result
}

// ------------------------------------------------------------ P-62: functions that ordinary programs use

/** [prefix] removed from the start, or the string itself when it does not start with it. */
public inline fun String.removePrefix(prefix: String): String {
    val text = this // a variable: Go rejects a constant slice bound that is out of range, even in a branch that never runs
    return if (text.startsWith(prefix)) text.substring(prefix.length) else text
}

/** [suffix] removed from the end, or the string itself when it does not end with it. */
public inline fun String.removeSuffix(suffix: String): String {
    val text = this
    return if (text.endsWith(suffix)) text.substring(0, text.length - suffix.length) else text
}

/** The part before the first [delimiter]; [missingDelimiterValue] (the string) when there is none. */
public inline fun String.substringBefore(delimiter: String, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.indexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(0, index)
}

public inline fun String.substringBefore(delimiter: Char, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.indexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(0, index)
}

/** The part after the first [delimiter]; [missingDelimiterValue] (the string) when there is none. */
public inline fun String.substringAfter(delimiter: String, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.indexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(index + delimiter.length)
}

public inline fun String.substringAfter(delimiter: Char, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.indexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(index + 1)
}

/** The part before the last [delimiter]; [missingDelimiterValue] (the string) when there is none. */
public inline fun String.substringBeforeLast(delimiter: String, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.lastIndexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(0, index)
}

public inline fun String.substringBeforeLast(delimiter: Char, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.lastIndexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(0, index)
}

/** The part after the last [delimiter]; [missingDelimiterValue] (the string) when there is none. */
public inline fun String.substringAfterLast(delimiter: String, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.lastIndexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(index + delimiter.length)
}

public inline fun String.substringAfterLast(delimiter: Char, missingDelimiterValue: String = this): String {
    val text = this
    val index = text.lastIndexOf(delimiter)
    return if (index < 0) missingDelimiterValue else text.substring(index + 1)
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Find(\$0, \$1, 2147483647, false, true)")
public fun String.lastIndexOf(string: String): Int

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.FindChar(\$0, \$1, 2147483647, false, true)")
public fun String.lastIndexOf(char: Char): Int

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TakeDrop(\$0, \$1, false, false)")
public fun String.take(n: Int): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TakeDrop(\$0, \$1, true, false)")
public fun String.takeLast(n: Int): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TakeDrop(\$0, \$1, false, true)")
public fun String.drop(n: Int): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TakeDrop(\$0, \$1, true, true)")
public fun String.dropLast(n: Int): String



/** The string, or the result of [defaultValue] when it is empty; `R` is a supertype of the receiver, so `s.ifEmpty { null }` is `String?` (Q400, P-79). */
@Suppress("BOUNDS_NOT_ALLOWED_IF_BOUNDED_BY_TYPE_PARAMETER", "CONFLICTING_UPPER_BOUNDS")
public inline fun <C, R> C.ifEmpty(defaultValue: () -> R): R where C : CharSequence, C : R {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return if (isEmpty()) defaultValue() else this
}

/** The string, or the result of [defaultValue] when it is blank; `R` is a supertype of the receiver (P-79). */
@Suppress("BOUNDS_NOT_ALLOWED_IF_BOUNDED_BY_TYPE_PARAMETER", "CONFLICTING_UPPER_BOUNDS")
public inline fun <C, R> C.ifBlank(defaultValue: () -> R): R where C : CharSequence, C : R {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return if (isBlank()) defaultValue() else this
}

/** True when [predicate] holds for some code point. */
public inline fun String.any(predicate: (Char) -> Boolean): Boolean {
    for (c in this) {
        if (predicate(c)) {
            return true
        }
    }
    return false
}

/** True when [predicate] holds for every code point. */
public inline fun String.all(predicate: (Char) -> Boolean): Boolean {
    for (c in this) {
        if (!predicate(c)) {
            return false
        }
    }
    return true
}

public inline fun String.count(predicate: (Char) -> Boolean): Int {
    var n = 0
    for (c in this) {
        if (predicate(c)) {
            n++
        }
    }
    return n
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimUnits(\$0, []rune{\$1}, true, true)")
public fun String.trim(vararg chars: Char): String

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.MatchAt(\$0, `github.com/evil-kt/kgo/rt/strutil`.UnitString(\$1), 0, false)")
public fun String.startsWith(char: Char): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Ends(\$0, `github.com/evil-kt/kgo/rt/strutil`.UnitString(\$1), false)")
public fun String.endsWith(char: Char): Boolean

@GoIntrinsic("unicode.IsLetter(\$0)")
public fun Char.isLetter(): Boolean

@GoIntrinsic("unicode.IsDigit(\$0)")
public fun Char.isDigit(): Boolean

public inline fun Char.isLetterOrDigit(): Boolean = isLetter() || isDigit()

/** Kotlin's `isWhitespace` set (`strutil.IsWhitespace`), not Go's `unicode.IsSpace`. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsWhitespace(\$0)")
public fun Char.isWhitespace(): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsUpperCase(\$0)")
public fun Char.isUpperCase(): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsLowerCase(\$0)")
public fun Char.isLowerCase(): Boolean

/**
 * The UTF-8 bytes of the string as a [ByteArray] **without a copy** (P-333, MK-01, ADR-0053): Go's `unsafe.Slice(unsafe.StringData(s), len(s))`. The bytes are the memory
 * of the string, which is read-only (a literal lives in read-only data): **never write to the array**, and do not hand it to code that does. Read-only uses (`bytes.equal`,
 * a parser reading `source[i]`, `w.write(s.unsafeBytes())`) save the copy of [encodeToByteArray]. Not Kotlin.
 */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.UnsafeBytes(\$0)")
public fun String.unsafeBytes(): ByteArray

public inline fun Char.isHighSurrogate(): Boolean = code >= 55296 && code <= 56319
public inline fun Char.isLowSurrogate(): Boolean = code >= 56320 && code <= 57343
public inline fun Char.isSurrogate(): Boolean = code >= 55296 && code <= 57343
