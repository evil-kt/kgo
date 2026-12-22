// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

// Package strutil implements Kotlin text operations. Positions are UTF-16 code units.
package strutil

import (
	"strconv"
	"strings"
	"unicode"
	"unicode/utf8"

	"github.com/evil-kt/kgo/rt"
)

func Atoi(s string) int { return *ParseInt[int](s, 10, 32, true) }

func AtoiOrNil(s string) *int { return ParseInt[int](s, 10, 32, false) }

// ParseInt64 is Kotlin's String.toLong.
func ParseInt64(s string) int64 {
	n, err := strconv.ParseInt(s, 10, 64)
	if err != nil {
		panic(numberFormatError(s))
	}
	return n
}

// ParseInt64OrNil is Kotlin's String.toLongOrNull (P-231): the box of a decimal Long, a leading - or + allowed, or nil (null) on bad input or a
// number outside the Long range.
func ParseInt64OrNil(s string) *int64 {
	n, err := strconv.ParseInt(s, 10, 64)
	if err != nil {
		return nil
	}
	return &n
}

// ParseUint64OrNil is Kotlin's String.toULongOrNull (P-258): the box of a decimal ULong, a leading + allowed (not on its own), or nil (null) on
// bad input, a - sign or a number beyond 2^64 - 1. Only ASCII digits count (Kotlin also takes the decimal digits of other scripts).
func ParseUint64OrNil(s string) *uint64 {
	if len(s) > 1 && s[0] == '+' {
		s = s[1:]
	}
	n, err := strconv.ParseUint(s, 10, 64)
	if err != nil {
		return nil
	}
	return &n
}

// ParseUint64 is Kotlin's String.toULong (P-258): as ParseUint64OrNil, a panic with Kotlin's NumberFormatException ("Invalid number format: 's'",
// the text of Kotlin's own unsigned parsing) on bad input.
func ParseUint64(s string) uint64 {
	n := ParseUint64OrNil(s)
	if n == nil {
		panic(rt.NewNumberFormatException(rt.Ptr("Invalid number format: '"+s+"'"), nil))
	}
	return *n
}

func SetLength(b *strings.Builder, n int) { BuilderLength(b, n) }

// ParseFloat is Kotlin's String.toDouble.
func ParseFloat(s string) float64 {
	f, err := strconv.ParseFloat(s, 64)
	if err != nil {
		panic(numberFormatError(s))
	}
	return f
}

// ParseFloatOrNil is Kotlin's String.toDoubleOrNull: the box of the number, or nil (null) on bad input (S3-09).
func ParseFloatOrNil(s string) *float64 {
	f, err := strconv.ParseFloat(s, 64)
	if err != nil {
		return nil
	}
	return &f
}

func PadStart(s string, n int, c rune) string { return Pad(s, n, c, true) }

func PadEnd(s string, n int, c rune) string { return Pad(s, n, c, false) }

// IsWhitespace is Kotlin's Char.isWhitespace (Character.isWhitespace or isSpaceChar): the separator categories Zs, Zl and Zp
// (including the no-break spaces) plus \t \n \u000B \f \r and the information separators U+001C..U+001F. Go's unicode.IsSpace
// differs in U+0085 (in Go, not in Kotlin) and U+001C..U+001F (in Kotlin, not in Go).
func IsWhitespace(r rune) bool {
	switch {
	case r >= '\t' && r <= '\r', r >= 0x1c && r <= 0x1f:
		return true
	case r < 0x80:
		return r == ' '
	}
	return unicode.Is(unicode.Z, r)
}

// Trim is Kotlin's String.trim: no leading or trailing characters of IsWhitespace.
func Trim(s string) string { return strings.TrimFunc(s, IsWhitespace) }

// TrimStart is Kotlin's String.trimStart.
func TrimStart(s string) string { return strings.TrimLeftFunc(s, IsWhitespace) }

// TrimEnd is Kotlin's String.trimEnd.
func TrimEnd(s string) string { return strings.TrimRightFunc(s, IsWhitespace) }

// IsBlank is Kotlin's String.isBlank: empty or only IsWhitespace characters.
func IsBlank(s string) bool {
	return strings.IndexFunc(s, func(r rune) bool { return !IsWhitespace(r) }) < 0
}

// IsNotBlank is Kotlin's String.isNotBlank.
func IsNotBlank(s string) bool { return !IsBlank(s) }

// Lines is Kotlin's String.lines: the text split at "\r\n", "\n" and "\r". A trailing line break gives a last empty line, "" is one empty line.
func Lines(s string) []string {
	var out []string
	start := 0
	for i := 0; i < len(s); i++ {
		switch s[i] {
		case '\n':
			out = append(out, s[start:i])
			start = i + 1
		case '\r':
			out = append(out, s[start:i])
			if i+1 < len(s) && s[i+1] == '\n' {
				i++
			}
			start = i + 1
		}
	}
	return append(out, s[start:])
}

func CharAt(s string, i int) rune { return UnitAt(s, i) }

// Bytes is Kotlin's String.bytes: the UTF-8 bytes as signed Bytes.
func Bytes(s string) []int8 {
	out := make([]int8, len(s))
	for i := 0; i < len(s); i++ {
		out[i] = int8(s[i])
	}
	return out
}

func numberFormatError(s string) rt.Throwable {
	return rt.NewNumberFormatException(rt.Ptr("For input string: \""+s+"\""), nil)
}

// NewBuilder is Kotlin's StringBuilder(String): a builder that holds s.
func NewBuilder(s string) *strings.Builder {
	b := new(strings.Builder)
	b.WriteString(s)
	return b
}

func IndexFrom(s, sub string, start int) int { return Find(s, sub, start, false, false) }

func HasPrefixFrom(s, prefix string, start int) bool { return MatchAt(s, prefix, start, false) }

// SplitAny is Kotlin's String.split(vararg delimiters: String) without a limit: the pieces between the matches of the delimiters, scanned from the left, the first delimiter of the list that
// matches at a position wins. Empty delimiters are ignored.
func SplitAny(s string, delims []string) []string {
	var out []string
	from := 0
	for i := 0; i < len(s); {
		matched := 0
		for _, d := range delims {
			if d != "" && strings.HasPrefix(s[i:], d) {
				matched = len(d)
				break
			}
		}
		if matched == 0 {
			i++
			continue
		}
		out = append(out, s[from:i])
		i += matched
		from = i
	}
	return append(out, s[from:])
}

// SplitAnyRunes is Kotlin's String.split(vararg delimiters: Char).
func SplitAnyRunes(s string, delims []rune) []string {
	strs := make([]string, len(delims))
	for i, r := range delims {
		strs[i] = string(r)
	}
	return SplitAny(s, strs)
}

func checkRadix(radix int) {
	if radix < 2 || radix > 36 {
		panic(rt.NewIllegalArgumentException(rt.Ptr("radix "+strconv.Itoa(radix)+" was not in valid range 2..36"), nil))
	}
}

func AtoiRadix(s string, radix int) int { return *ParseInt[int](s, radix, 32, true) }

func ToIntOrNilRadix(s string, radix int) *int { return ParseInt[int](s, radix, 32, false) }

// ParseInt64OrNilRadix is Kotlin's String.toLongOrNull(radix) (P-231): the box of the number, or nil. A radix outside 2..36 panics with an
// IllegalArgumentException.
func ParseInt64OrNilRadix(s string, radix int) *int64 {
	checkRadix(radix)
	n, err := strconv.ParseInt(s, radix, 64)
	if err != nil {
		return nil
	}
	return &n
}

// FormatRadix is Kotlin's Int.toString(radix) / Long.toString(radix).
func FormatRadix(n int64, radix int) string {
	checkRadix(radix)
	return strconv.FormatInt(n, radix)
}

// indentWidth is Kotlin's indentWidth: the number of leading IsWhitespace characters, the whole length of a blank line.
func indentWidth(s string) int {
	n := 0
	for _, r := range s {
		if !IsWhitespace(r) {
			break
		}
		n++
	}
	return n
}

// dropRunes is Kotlin's String.drop(n) for the whitespace prefix of a line: n code points (all whitespace, so one UTF-16 char each).
func dropRunes(s string, n int) string {
	for i := range s {
		if n == 0 {
			return s[i:]
		}
		n--
	}
	return ""
}

// reindent is Kotlin's reindent: a blank first and last line are dropped, cut maps a line (ok false keeps it unchanged), the result is prefixed with indent.
func reindent(lines []string, indent string, cut func(string) (string, bool)) string {
	last := len(lines) - 1
	out := make([]string, 0, len(lines))
	for i, l := range lines {
		if (i == 0 || i == last) && IsBlank(l) {
			continue
		}
		if c, ok := cut(l); ok {
			l = indent + c
		}
		out = append(out, l)
	}
	return strings.Join(out, "\n")
}

// ReplaceIndent is Kotlin's String.replaceIndent(newIndent): the minimal common indent of the non-blank lines is replaced by newIndent, a blank first and last
// line are dropped (P-301).
func ReplaceIndent(s, newIndent string) string {
	lines := Lines(s)
	minIndent := -1
	for _, l := range lines {
		if IsBlank(l) {
			continue
		}
		if w := indentWidth(l); minIndent < 0 || w < minIndent {
			minIndent = w
		}
	}
	if minIndent < 0 {
		minIndent = 0
	}
	return reindent(lines, newIndent, func(l string) (string, bool) { return dropRunes(l, minIndent), true })
}

// TrimIndent is Kotlin's String.trimIndent: ReplaceIndent with "".
func TrimIndent(s string) string { return ReplaceIndent(s, "") }

// ReplaceIndentByMargin is Kotlin's String.replaceIndentByMargin: a line whose first non-blank character starts marginPrefix loses everything up to and including
// it, any other line is kept. A blank marginPrefix is an IllegalArgumentException.
func ReplaceIndentByMargin(s, newIndent, marginPrefix string) string {
	if IsBlank(marginPrefix) {
		panic(rt.NewIllegalArgumentException(rt.Ptr("marginPrefix must be non-blank string."), nil))
	}
	return reindent(Lines(s), newIndent, func(l string) (string, bool) {
		rest := strings.TrimLeftFunc(l, IsWhitespace)
		if rest != "" && strings.HasPrefix(rest, marginPrefix) {
			return rest[len(marginPrefix):], true
		}
		return "", false
	})
}

// TrimMargin is Kotlin's String.trimMargin(marginPrefix).
func TrimMargin(s, marginPrefix string) string { return ReplaceIndentByMargin(s, "", marginPrefix) }

// PrependIndent is Kotlin's String.prependIndent: indent before every non-blank line, a blank line shorter than indent becomes indent.
func PrependIndent(s, indent string) string {
	lines := Lines(s)
	for i, l := range lines {
		switch {
		case !IsBlank(l):
			lines[i] = indent + l
		case utf8.RuneCountInString(l) < utf8.RuneCountInString(indent):
			lines[i] = indent
		}
	}
	return strings.Join(lines, "\n")
}
