// Package text16 keeps the public ABI as a Go string. Valid Unicode uses
// regular UTF-8. When a UTF-16 slice contains only half a surrogate pair its
// three-byte WTF-8 encoding preserves the unit for a subsequent Kotlin call.
package text16

import (
	"strings"
	"unicode"
	"unicode/utf16"
	"unicode/utf8"
)

func Decode(s string) (rune, int) {
	if len(s) >= 3 && s[0] == 0xed && s[1]&0xe0 == 0xa0 && s[2]&0xc0 == 0x80 {
		return 0xd800 | rune(s[1]&0x1f)<<6 | rune(s[2]&63), 3
	}
	return utf8.DecodeRuneInString(s)
}

func Length(s string) int {
	n := 0
	for len(s) > 0 {
		if s[0] < 128 {
			s = s[1:]
			n++
			continue
		}
		r, k := Decode(s)
		n++
		if r > 0xffff {
			n++
		}
		s = s[k:]
	}
	return n
}
func At(s string, i int) (rune, bool) {
	for len(s) > 0 && i >= 0 {
		r, k := Decode(s)
		if r > 0xffff {
			if i < 2 {
				high, low := utf16.EncodeRune(r)
				if i == 0 {
					return high, true
				}
				return low, true
			}
			i -= 2
		} else {
			if i == 0 {
				return r, true
			}
			i--
		}
		s = s[k:]
	}
	return 0, false
}
func Units(s string) []rune {
	out := make([]rune, 0, len(s))
	for len(s) > 0 {
		r, k := Decode(s)
		if r <= 0xffff {
			out = append(out, r)
		} else {
			a, b := utf16.EncodeRune(r)
			out = append(out, a, b)
		}
		s = s[k:]
	}
	return out
}

func Char(c rune) string {
	if utf16.IsSurrogate(c) {
		return string([]byte{0xed, 0x80 | byte(c>>6)&63, 0x80 | byte(c)&63})
	}
	return string(c)
}
func Text(units []rune) string {
	var b strings.Builder
	b.Grow(len(units))
	for i := 0; i < len(units); i++ {
		r := units[i]
		if !utf16.IsSurrogate(r) {
			b.WriteRune(r)
			continue
		}
		if i+1 < len(units) && r < 0xdc00 && 0xdc00 <= units[i+1] && units[i+1] <= 0xdfff {
			b.WriteRune(utf16.DecodeRune(r, units[i+1]))
			i++
		} else {
			b.WriteString(Char(r))
		}
	}
	return b.String()
}
func Reverse(s string) string {
	x := Units(s)
	for i, j := 0, len(x)-1; i < j; i, j = i+1, j-1 {
		x[i], x[j] = x[j], x[i]
	}
	for i := 1; i < len(x); i++ {
		if x[i-1] >= 0xdc00 && x[i-1] <= 0xdfff && x[i] >= 0xd800 && x[i] < 0xdc00 {
			x[i-1], x[i] = x[i], x[i-1]
			i++
		}
	}
	return Text(x)
}
func Compare(a, b string) int {
	x, y := Units(a), Units(b)
	for i := 0; i < len(x) && i < len(y); i++ {
		if x[i] != y[i] {
			return int(x[i] - y[i])
		}
	}
	return len(x) - len(y)
}
func Equal(a, b rune, ignore bool) bool {
	if a == b {
		return true
	}
	if !ignore {
		return false
	}
	upperA, upperB := unicode.ToUpper(a), unicode.ToUpper(b)
	return upperA == upperB || unicode.ToLower(upperA) == unicode.ToLower(upperB)
}
func AtMatch(hay []rune, start int, needle []rune, ignore bool) bool {
	if start < 0 || start > len(hay)-len(needle) {
		return false
	}
	for i, c := range needle {
		if !Equal(hay[start+i], c, ignore) {
			return false
		}
	}
	return true
}
func Index(hay, needle []rune, start int, ignore, back bool) int {
	last := len(hay) - len(needle)
	if back {
		for i := min(start, last); i >= 0; i-- {
			if AtMatch(hay, i, needle, ignore) {
				return i
			}
		}
	} else {
		if len(needle) == 0 {
			return max(0, min(start, len(hay)))
		}
		for i := max(start, 0); i <= last; i++ {
			if AtMatch(hay, i, needle, ignore) {
				return i
			}
		}
	}
	return -1
}

// Encode joins surrogate pairs split by a Kotlin operation. A single
// unpaired unit becomes one replacement byte. The second result distinguishes
// malformed text for the strict encodeToByteArray overload.
func Encode(s string) (string, bool) {
	if utf8.ValidString(s) {
		return s, true
	}
	s = Text(Units(s))
	if utf8.ValidString(s) {
		return s, true
	}
	var b strings.Builder
	b.Grow(len(s))
	for len(s) > 0 {
		r, n := Decode(s)
		if utf16.IsSurrogate(r) {
			r = '?'
		}
		b.WriteRune(r)
		s = s[n:]
	}
	return b.String(), false
}
