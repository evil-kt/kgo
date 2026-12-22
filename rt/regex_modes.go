package rt

import (
	"regexp"
	"strconv"
	"strings"
	"unicode/utf8"

	"github.com/evil-kt/kgo/rt/internal/regexvm"
	"github.com/evil-kt/kgo/rt/internal/text16"
)

// Kotlin's line, character-class and comment flags apply to a lexical
// group. Only top-level changes remain visible through Regex.options.
type regexMode struct {
	fold, unicode, classes, unix, multi, dotAll, comments, literal, canonical bool
}

func initialMode(options map[RegexOption]struct{}) regexMode {
	var m regexMode
	_, m.fold = options[RegexOptionIgnoreCase]
	m.unicode = m.fold
	_, m.multi = options[RegexOptionMultiline]
	_, m.dotAll = options[RegexOptionDotMatchesAll]
	_, m.comments = options[RegexOptionComments]
	_, m.literal = options[RegexOptionLiteral]
	_, m.unix = options[RegexOptionUnixLines]
	_, m.canonical = options[RegexOptionCanonEq]
	return m
}
func (m regexMode) options() map[RegexOption]struct{} {
	result := make(map[RegexOption]struct{})
	for i, enabled := range []bool{m.fold, m.multi, m.literal, m.unix, m.comments, m.dotAll, m.canonical} {
		if enabled {
			result[RegexOption(i)] = struct{}{}
		}
	}
	return result
}
func (m regexMode) flags(s string) (regexMode, int, bool) {
	enabled := true
	for i := 0; i < len(s); i++ {
		switch s[i] {
		case 'c':
			m.canonical = enabled
		case 'i':
			m.fold = enabled
		case 'u':
			m.unicode = enabled
		case 'U':
			m.classes, m.unicode = enabled, enabled
		case 'm':
			m.multi = enabled
		case 'd':
			m.unix = enabled
		case 's':
			m.dotAll = enabled
		case 'x':
			m.comments = enabled
		case '-':
			if !enabled {
				regexError("Repeated flag separator")
			}
			enabled = false
		case ':', ')':
			return m, i + 1, i > 0
		default:
			return m, 0, false
		}
	}
	return m, 0, false
}
func (m regexMode) skip(s string) int {
	if !m.comments || m.literal {
		return 0
	}
	for i := 0; i < len(s); {
		switch s[i] {
		case ' ', '\t', '\n', '\r', '\f', '\v':
			i++
		case '#':
			i++
			for i < len(s) {
				v, n := text16.Decode(s[i:])
				if v == '\n' || !m.unix && (v == '\r' || v == 0x85 || v == 0x2028 || v == 0x2029) {
					break
				}
				i += n
			}
		default:
			return i
		}
		if i == len(s) {
			return i
		}
	}
	return 0
}
func (m regexMode) literalRune(c rune) string {
	if c >= 0xd800 && c <= 0xdfff {
		return `\x{` + strconv.FormatInt(int64(c), 16) + "}"
	}
	if m.fold {
		if m.unicode {
			if c == 'i' || c == 'I' || c == 'İ' || c == 'ı' {
				return "[Iiİı]"
			}
			return "(?i:" + regexp.QuoteMeta(string(c)) + ")"
		}
		if c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' {
			return string([]rune{'[', c, c ^ 32, ']'})
		}
	}
	return regexp.QuoteMeta(string(c))
}

const (
	horizontal   = `\x09\x20\xA0\x{1680}\x{180E}\x{2000}-\x{200A}\x{202F}\x{205F}\x{3000}`
	vertical     = `\x0A-\x0D\x85\x{2028}\x{2029}`
	javaSpace    = `\x09-\x0D\x20`
	unicodeSpace = javaSpace + `\x85\xA0\x{1680}\x{2000}-\x{200A}\x{2028}\x{2029}\x{202F}\x{205F}\x{3000}`
	unicodeWord  = `\p{L}\p{M}\p{Nd}\p{Nl}\p{Pc}\x{200C}\x{200D}`
)

func (m regexMode) shortClass(c byte) string {
	var chars string
	switch c | 32 {
	case 'h':
		chars = horizontal
	case 'v':
		chars = vertical
	case 's':
		chars = javaSpace
		if m.classes {
			chars = unicodeSpace
		}
	case 'd':
		if m.classes {
			chars = `\p{Nd}`
		}
	case 'w':
		if m.classes {
			chars = unicodeWord
		}
	}
	if chars == "" {
		return ""
	}
	if c >= 'A' && c <= 'Z' {
		chars = "^" + chars
	}
	return "[" + chars + "]"
}

// Most inputs can stay on the linear-time Go engine. Only request the
// extra assertion semantics when the input can expose a difference.
type regexChecks uint8

const (
	checkWordMarks regexChecks = 1 << iota
	checkLineStarts
	checkUnicodeLines
	checkFinalLF
	checkFinalUnicode
)

var fastAnchors = strings.NewReplacer(
	"(?@asciiWord)", `\b`, "(?@asciiNonWord)", `\B`,
	"(?@begin)", "(?m:^)", "(?@beginD)", "(?m:^)",
	"(?@end)", "(?m:$)", "(?@endD)", "(?m:$)",
	"(?@final)", `\z`, "(?@finalD)", `\z`,
)

func (p *regexParser) anchor(kind string) string {
	switch kind {
	case "final":
		p.checks |= checkFinalLF
		if !p.mode.unix {
			p.checks |= checkFinalUnicode
		}
	case "begin", "end":
		if kind == "begin" {
			p.checks |= checkLineStarts
		}
		if !p.mode.unix {
			p.checks |= checkUnicodeLines
		}
	}
	if p.mode.unix {
		kind += "D"
	}
	return "(?@" + kind + ")"
}

type regexGroup struct {
	start int
	mode  regexMode
}
type regexParser struct {
	mode   regexMode
	out    []byte
	groups []regexGroup
	last   int
	checks regexChecks
}

func (p *regexParser) add(atom string) {
	p.last = len(p.out)
	p.out = append(p.out, atom...)
}
func (p *regexParser) group(s string) int {
	if strings.HasPrefix(s, "(?@") || strings.HasPrefix(s, "(?P<") {
		regexError("Invalid group syntax")
	}
	mode := p.mode
	header := "("
	length := 1
	if strings.HasPrefix(s, "(?") {
		if updated, n, ok := mode.flags(s[2:]); ok {
			if s[n+1] == ')' {
				p.mode = updated
				return n + 2
			}
			mode, header, length = updated, "(?:", n+2
		} else {
			for _, prefix := range []string{"(?:", "(?<=", "(?<!", "(?=", "(?!", "(?>"} {
				if strings.HasPrefix(s, prefix) {
					header, length = prefix, len(prefix)
					break
				}
			}
			if length == 1 && strings.HasPrefix(s, "(?<") {
				end := strings.IndexByte(s, '>')
				if end < 0 {
					regexError("Unclosed group name")
				}
				header, length = s[:end+1], end+1
			}
			if length == 1 {
				regexError("Unsupported group modifier")
			}
		}
	}
	if len(p.groups) >= 512 {
		regexError("Regular expression nesting is too deep")
	}
	p.groups = append(p.groups, regexGroup{len(p.out), p.mode})
	p.mode = mode
	p.out = append(p.out, header...)
	p.last = -1
	return length
}
func (p *regexParser) repeat(s string) int {
	n := 1
	if s[0] == '{' {
		for n < len(s) && s[n] >= '0' && s[n] <= '9' {
			n++
		}
		if n == 1 {
			regexError("Invalid repetition count")
		}
		if n < len(s) && s[n] == ',' {
			n++
			for n < len(s) && s[n] >= '0' && s[n] <= '9' {
				n++
			}
		}
		if n >= len(s) || s[n] != '}' {
			regexError("Unclosed repetition count")
		}
		n++
		if p.last < 0 {
			p.add("(?:)")
		}
	}
	if p.last < 0 {
		regexError("Missing expression before quantifier")
	}
	if n < len(s) && s[n] == '+' {
		// Possessive quantifiers commit to the first greedy match.
		atom := string(p.out[p.last:])
		p.out = append(p.out[:p.last], "(?>"...)
		p.out = append(p.out, atom...)
		p.out = append(p.out, s[:n]...)
		p.out = append(p.out, ')')
		n++
	} else {
		if n < len(s) && s[n] == '?' {
			n++
		}
		p.out = append(p.out, s[:n]...)
	}
	p.last = -1
	return n
}

// Read an escape as one atom so a following quantifier applies to its
// entire form, including a named backreference or a Unicode code point.
func escapeWidth(s string) int {
	if len(s) < 2 {
		regexError("Trailing backslash")
	}
	_, width := text16.Decode(s[1:])
	n := 1 + width
	if n >= len(s) {
		return n
	}
	switch s[1] {
	case 'k':
		if s[n] == '<' {
			if i := strings.IndexByte(s[n:], '>'); i >= 0 {
				return n + i + 1
			}
		}
	case 'u':
		if hi, ok := unicodeEscape(s); ok {
			if lo, ok := unicodeEscape(s[6:]); ok && IsSurrogatePair(hi, lo) {
				return 12
			}
			return 6
		}
	case 'c':
		return 3
	case 'x', 'p', 'P':
		if s[n] == '{' {
			if end := strings.IndexByte(s[n:], '}'); end >= 0 {
				return n + end + 1
			}
			regexError("Unclosed character escape")
		}
		if s[1] == 'x' {
			return min(4, len(s))
		}
		return 3
	default:
		if s[1] >= '0' && s[1] <= '9' {
			for n < len(s) && s[n] >= '0' && s[n] <= '9' {
				n++
			}
		}
	}
	return n
}
func (p *regexParser) escape(s string) int {
	n := escapeWidth(s)
	key := s[1]
	token := s[:n]
	m := p.mode
	switch key {
	case 'R':
		token = `(?:\r\n|[` + vertical + "])"
	case 'Z':
		token = p.anchor("final")
	case 'G':
		token = "(?@search)"
	case 'e':
		token = `\x1B`
	case 'c':
		if n < 3 || s[2] >= 128 {
			regexError("Invalid control escape")
		}
		token = m.literalRune(rune(s[2] ^ 64))
	case 'X':
		token = "(?@cluster)"
	case 'b', 'B':
		if key == 'b' && strings.HasPrefix(s, `\b{g}`) {
			n = 5
			token = "(?@grapheme)"
		} else if m.classes {
			token = "(?@word)"
			if key == 'B' {
				token = "(?@nonword)"
			}
		} else {
			p.checks |= checkWordMarks
			token = "(?@asciiWord)"
			if key == 'B' {
				token = "(?@asciiNonWord)"
			}
		}
	case 'p', 'P':
		token = m.property(token)
		if m.canonical {
			token = "(?~C" + token + ")"
		}
	default:
		if set := m.shortClass(key); set != "" {
			token = set
		} else if m.fold && (key >= '1' && key <= '9' || key == 'k' || key == 'u' || key == 'x') {
			token = "(?i:" + token + ")"
		}
	}
	p.add(token)
	return n
}

func rewriteRegex(s string, options map[RegexOption]struct{}) (string, regexMode, regexChecks) {
	p := regexParser{mode: initialMode(options), last: -1}
	canonicalLiterals := p.mode.canonical && !p.mode.literal
	quoted := false
	for i := 0; i < len(s); {
		if !quoted {
			i += p.mode.skip(s[i:])
			if i == len(s) {
				break
			}
		}
		if !p.mode.literal && strings.HasPrefix(s[i:], `\Q`) && !quoted {
			quoted = true
			i += 2
			continue
		}
		if quoted && strings.HasPrefix(s[i:], `\E`) {
			quoted = false
			i += 2
			continue
		}
		if p.mode.literal || quoted {
			c, n := text16.Decode(s[i:])
			p.add(p.mode.literalRune(c))
			i += n
			continue
		}
		switch s[i] {
		case '\\':
			i += p.escape(s[i:])
		case '(':
			i += p.group(s[i:])
		case ')':
			if len(p.groups) == 0 {
				regexError("Unmatched closing parenthesis")
			}
			top := p.groups[len(p.groups)-1]
			p.groups = p.groups[:len(p.groups)-1]
			p.mode, p.last = top.mode, top.start
			p.out = append(p.out, ')')
			i++
		case '|':
			p.last = -1
			p.out = append(p.out, '|')
			i++
		case '*', '+', '?', '{':
			i += p.repeat(s[i:])
		case '[':
			chars, width := p.mode.characterClass(s[i:], 0)
			if p.mode.canonical {
				chars = "(?~C" + chars + ")"
			}
			p.add(chars)
			i += width
		case '^':
			if p.mode.multi {
				p.add(p.anchor("begin"))
			} else {
				p.add(`\A`)
			}
			i++
		case '$':
			kind := "final"
			if p.mode.multi {
				kind = "end"
			}
			p.add(p.anchor(kind))
			i++
		case '.':
			atom := `[^\n\r\x85\x{2028}\x{2029}]`
			if p.mode.dotAll {
				atom = "(?s:.)"
			} else if p.mode.unix {
				atom = "."
			}
			if p.mode.canonical {
				atom = "(?~D" + atom + ")"
			}
			p.add(atom)
			i++
		default:
			c, n := text16.Decode(s[i:])
			if canonicalLiterals {
				if decomposed, size := regexvm.CanonicalPrefix(s[i:]); size > 0 {
					var token strings.Builder
					if p.mode.fold {
						token.WriteString("(?~F")
					} else {
						token.WriteString("(?~L")
					}
					for _, r := range decomposed {
						regexLiteralRune(&token, r)
					}
					token.WriteByte(')')
					atom := token.String()
					if raw := s[i : i+size]; regexvm.HasCanonicalAlias(raw) {
						atom = "(?:" + regexp.QuoteMeta(raw) + "|" + atom + ")"
					}
					p.add(atom)
					i += size
					continue
				}
			}
			if c == utf8.RuneError && n == 1 {
				regexError("Invalid pattern encoding")
			}
			p.add(p.mode.literalRune(c))
			i += n
		}
	}
	if len(p.groups) != 0 {
		regexError("Unclosed group")
	}
	return string(p.out), p.mode, p.checks
}
