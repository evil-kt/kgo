package rt

import (
	"strconv"
	"strings"
	"unicode/utf16"
	"unicode/utf8"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

func regexLiteralRune(out *strings.Builder, c rune) {
	// Go's regexp parser rejects raw UTF-8 encodings of isolated UTF-16
	// surrogates. A hexadecimal escape preserves their code-unit value.
	out.WriteString("\\x{")
	out.WriteString(strconv.FormatInt(int64(c), 16))
	out.WriteByte('}')
}

func groupNameValid(name string) bool {
	if len(name) == 0 {
		return false
	}
	for i, c := range name {
		if c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || i > 0 && c >= '0' && c <= '9' {
			continue
		}
		return false
	}
	return true
}

func unicodeEscape(text string) (rune, bool) {
	if len(text) < 6 || !strings.HasPrefix(text, "\\u") {
		return 0, false
	}
	n, err := strconv.ParseUint(text[2:6], 16, 16)
	return rune(n), err == nil
}

// Prepare Kotlin escape forms before handing a regular expression to Go.
// In particular, a decimal group reference is not an octal escape.
// Quoted regions and character classes have their own interpretation.
func prepareRegex(src string) (string, bool) {
	var out strings.Builder
	out.Grow(len(src))
	references, class, quoted := false, false, false
	names := map[string]bool{}
	groups := 0
	for i := 0; i < len(src); {
		if quoted && strings.HasPrefix(src[i:], "\\E") {
			out.WriteString("\\E")
			i += 2
			quoted = false
			continue
		}
		c, n := text16.Decode(src[i:])
		if utf16.IsSurrogate(c) {
			if quoted {
				out.WriteString("\\E")
			}
			regexLiteralRune(&out, c)
			if quoted {
				out.WriteString("\\Q")
			}
			i += n
			continue
		}
		if quoted {
			out.WriteString(src[i : i+n])
			i += n
			continue
		}
		if c == '\\' && i+n < len(src) {
			next, width := text16.Decode(src[i+n:])
			switch {
			case next == 'Q' && !class:
				quoted = true
			case next == '0':
				// Octal literals have a leading zero and one to three
				// additional digits. Their value must fit in one byte.
				j := i + 2
				value := 0
				for j < len(src) && j < i+5 && src[j] >= '0' && src[j] <= '7' {
					updated := value*8 + int(src[j]-'0')
					if updated > 255 {
						break
					}
					value = updated
					j++
				}
				if j == i+2 {
					regexError("Illegal octal escape")
				}
				regexLiteralRune(&out, rune(value))
				i = j
				continue
			case !class && next >= '1' && next <= '9':
				references = true
				index := int(next - '0')
				j := i + 2
				for j < len(src) && src[j] >= '0' && src[j] <= '9' {
					candidate := index*10 + int(src[j]-'0')
					if candidate > groups {
						break
					}
					index = candidate
					j++
				}
				if index > groups {
					// An invalid numeric reference can never participate in
					// a match. A later alternative may still match normally.
					out.WriteString("(?!)")
				} else {
					out.WriteString("(?:\\")
					out.WriteString(strconv.Itoa(index))
					out.WriteByte(')')
				}
				i = j
				continue
			case !class && next == 'k':
				if !strings.HasPrefix(src[i:], "\\k<") {
					regexError("Expected named group reference")
				}
				end := strings.IndexByte(src[i+3:], '>')
				if end < 0 || !names[src[i+3:i+3+end]] {
					regexError("Unknown named group reference")
				}
				references = true
				out.WriteString(src[i : i+4+end])
				i += 4 + end
				continue
			case next == 'u':
				code, ok := unicodeEscape(src[i:])
				if !ok {
					regexError("Invalid Unicode escape")
				}
				i += 6
				if low, ok := unicodeEscape(src[i:]); ok && IsSurrogatePair(code, low) {
					code = utf16.DecodeRune(code, low)
					i += 6
				}
				regexLiteralRune(&out, code)
				continue
			case next >= utf8.RuneSelf:
				regexLiteralRune(&out, next)
				i += n + width
				continue
			}
			out.WriteString(src[i : i+n+width])
			i += n + width
			continue
		}
		if c == '[' {
			class = true
		}
		if c == ']' {
			class = false
		}
		if !class && c == '(' {
			tail := src[i:]
			if !strings.HasPrefix(tail, "(?") {
				groups++
			}
			prefix := 0
			if strings.HasPrefix(tail, "(?<") && !strings.HasPrefix(tail, "(?<=") && !strings.HasPrefix(tail, "(?<!") {
				prefix = 3
			}
			if strings.HasPrefix(tail, "(?P<") {
				prefix = 4
			}
			if prefix > 0 {
				end := strings.IndexByte(tail[prefix:], '>')
				if end < 0 {
					regexError("Unclosed capture name")
				}
				name := tail[prefix : prefix+end]
				if !groupNameValid(name) {
					regexError("Invalid capture name " + name)
				}
				if names[name] {
					regexError("Duplicate capture name " + name)
				}
				names[name] = true
				groups++
			}
		}
		out.WriteString(src[i : i+n])
		i += n
	}
	return out.String(), references
}
