package strutil

import (
	"github.com/evil-kt/kgo/rt"
	"github.com/evil-kt/kgo/rt/internal/text16"
	"strings"
	"unicode"
)

func Digit(c rune, radix int, required bool) *int {
	checkRadix(radix)
	n := -1
	switch {
	case c >= '0' && c <= '9':
		n = int(c - '0')
	case c >= 'a' && c <= 'z':
		n = int(c - 'a' + 10)
	case c >= 'A' && c <= 'Z':
		n = int(c - 'A' + 10)
	case c >= 0xff21 && c <= 0xff3a:
		n = int(c - 0xff21 + 10)
	case c >= 0xff41 && c <= 0xff5a:
		n = int(c - 0xff41 + 10)
	case unicode.IsDigit(c):
		for _, z := range unicode.Digit.R16 {
			if uint32(z.Lo) <= uint32(c) && uint32(c) <= uint32(z.Hi) {
				n = int(c-rune(z.Lo)) % 10
				break
			}
		}
	}
	if n < 0 || n >= radix {
		if required {
			panic(rt.NewIllegalArgumentException(rt.Ptr("Not a valid digit"), nil))
		}
		return nil
	}
	return &n
}
func DigitChar(i, radix int) rune {
	checkRadix(radix)
	if i < 0 || i >= radix {
		panic(rt.NewIllegalArgumentException(rt.Ptr("Not a valid digit"), nil))
	}
	return rune("0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"[i])
}
func Upper(c rune) string {
	if s, ok := uppercaseExpansion[c]; ok {
		return s
	}
	return text16.Char(unicode.ToUpper(c))
}
func Lower(c rune) string {
	if s, ok := lowercaseExpansion[c]; ok {
		return s
	}
	return text16.Char(unicode.ToLower(c))
}
func Title(c rune) string {
	if s, ok := titlecaseExpansion[c]; ok {
		return s
	}
	return text16.Char(unicode.ToTitle(c))
}
func Uppercase(s string) string {
	var out strings.Builder
	for len(s) > 0 {
		c, n := text16.Decode(s)
		out.WriteString(Upper(c))
		s = s[n:]
	}
	return out.String()
}

// Unicode Uppercase/Lowercase include characters beyond Lu/Ll, such as
// Roman numerals and the feminine ordinal indicator.
func IsUpperCase(c rune) bool { return unicode.IsUpper(c) || unicode.Is(unicode.Other_Uppercase, c) }
func IsLowerCase(c rune) bool { return unicode.IsLower(c) || unicode.Is(unicode.Other_Lowercase, c) }
func cased(c rune) bool       { return IsUpperCase(c) || IsLowerCase(c) || unicode.IsTitle(c) }
func caseIgnorable(c rune) bool {
	return unicode.Is(unicode.Mn, c) || unicode.Is(unicode.Cf, c) || unicode.Is(unicode.Lm, c) || unicode.Is(unicode.Sk, c) || c == '\''
}
func Lowercase(s string) string {
	var out strings.Builder
	prev := false
	for len(s) > 0 {
		c, n := text16.Decode(s)
		s = s[n:]
		if c == 0x03a3 && prev {
			final := true
			for _, r := range s {
				if !caseIgnorable(r) {
					final = !cased(r)
					break
				}
			}
			if final {
				c = 0x03c2
			}
		}
		out.WriteString(Lower(c))
		if !caseIgnorable(c) {
			prev = cased(c)
		}
	}
	return out.String()
}
func Prefix(a, b string, ignore, suffix bool) string {
	x, y := text16.Units(a), text16.Units(b)
	n := min(len(x), len(y))
	if suffix {
		for i := 0; i < n; i++ {
			if !text16.Equal(x[len(x)-i-1], y[len(y)-i-1], ignore) {
				n = i
				break
			}
		}
		if surrogateAt(x, len(x)-n-1) || surrogateAt(y, len(y)-n-1) {
			n--
		}
		return text16.Text(x[len(x)-n:])
	}
	for i := 0; i < n; i++ {
		if !text16.Equal(x[i], y[i], ignore) {
			n = i
			break
		}
	}
	if surrogateAt(x, n-1) || surrogateAt(y, n-1) {
		n--
	}
	return text16.Text(x[:n])
}
func surrogateAt(x []rune, i int) bool {
	return i >= 0 && i+1 < len(x) && x[i] >= 0xd800 && x[i] <= 0xdbff && x[i+1] >= 0xdc00 && x[i+1] <= 0xdfff
}
func HasPair(s string, i int) bool { return surrogateAt(text16.Units(s), i) }
