package rt

import (
	"regexp/syntax"
	"sort"
	"strings"
	"sync"
	"unicode"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

// Intersections and nested classes are resolved at pattern construction.
// Emit a single flattened character class so matching stays on the regular
// expression engine, with no extra work for each character in the input.
type runeInterval struct{ lo, hi rune }
type regexSet []runeInterval

func (s regexSet) normalize() regexSet {
	sort.Slice(s, func(i, j int) bool { return s[i].lo < s[j].lo })
	out := s[:0]
	for _, r := range s {
		if n := len(out); n > 0 && r.lo <= out[n-1].hi+1 {
			out[n-1].hi = max(out[n-1].hi, r.hi)
		} else {
			out = append(out, r)
		}
	}
	return out
}
func (s regexSet) inverse() regexSet {
	var out regexSet
	var pos rune
	for _, r := range s {
		if pos < r.lo {
			out = append(out, runeInterval{pos, r.lo - 1})
		}
		pos = r.hi + 1
	}
	if pos <= unicode.MaxRune {
		out = append(out, runeInterval{pos, unicode.MaxRune})
	}
	return out
}
func (s regexSet) intersect(t regexSet) regexSet {
	var out regexSet
	for i, j := 0, 0; i < len(s) && j < len(t); {
		a, b := s[i], t[j]
		if lo, hi := max(a.lo, b.lo), min(a.hi, b.hi); lo <= hi {
			out = append(out, runeInterval{lo, hi})
		}
		if a.hi < b.hi {
			i++
		} else {
			j++
		}
	}
	return out
}
func (s regexSet) contains(c rune) bool {
	pos := sort.Search(len(s), func(i int) bool { return s[i].hi >= c })
	return pos < len(s) && s[pos].lo <= c
}
func (s regexSet) pattern() string {
	if len(s) == 0 {
		return `[^\x00-\x{10ffff}]`
	}
	var out strings.Builder
	out.WriteByte('[')
	// Prefer the smaller of a set and its complement.
	if s[0].lo == 0 && s[len(s)-1].hi == unicode.MaxRune && len(s) > 1 {
		out.WriteByte('^')
		s = s.inverse()
	}
	for _, r := range s {
		regexLiteralRune(&out, r.lo)
		if r.lo != r.hi {
			out.WriteByte('-')
			regexLiteralRune(&out, r.hi)
		}
	}
	out.WriteByte(']')
	return out.String()
}

// Ranges in Unicode case-insensitive mode also test the upper-case
// mapping and its lower-case mapping. Closing the entire range under
// SimpleFold would add characters that do not satisfy either predicate.
type foldedRange struct{ value, upper, lower rune }

var caseMappings = sync.OnceValue(func() []foldedRange {
	var out []foldedRange
	for _, span := range unicode.CaseRanges {
		for ch := rune(span.Lo); ch <= rune(span.Hi); ch++ {
			upper := unicode.ToUpper(ch)
			out = append(out, foldedRange{ch, upper, unicode.ToLower(upper)})
		}
	}
	return out
})

func (m regexMode) classBody(body string) regexSet {
	if body == "" {
		return nil
	}
	source, _ := prepareRegex("[" + body + "]")
	flags := syntax.Perl
	tree, err := syntax.Parse(source, flags)
	if err != nil {
		regexError(err.Error())
	}
	var set regexSet
	switch tree.Op {
	case syntax.OpAnyChar:
		return regexSet{{0, unicode.MaxRune}}
	case syntax.OpAnyCharNotNL:
		return regexSet{{0, 9}, {11, unicode.MaxRune}}
	case syntax.OpLiteral:
		c := tree.Rune[0]
		set = append(set, runeInterval{c, c})
	case syntax.OpCharClass:
		for i := 0; i < len(tree.Rune); i += 2 {
			set = append(set, runeInterval{tree.Rune[i], tree.Rune[i+1]})
		}
	default:
		regexError("Invalid character class")
	}
	if m.fold && !m.unicode {
		extra := regexSet{}
		for c := 'a'; c <= 'z'; c++ {
			if set.contains(c) {
				extra = append(extra, runeInterval{c - 32, c - 32})
			}
			if set.contains(c - 32) {
				extra = append(extra, runeInterval{c, c})
			}
		}
		set = append(set, extra...).normalize()
	} else if m.fold {
		extra := regexSet{}
		for _, entry := range caseMappings() {
			if set.contains(entry.upper) || set.contains(entry.lower) {
				extra = append(extra, runeInterval{entry.value, entry.value})
			}
		}
		if tree.Op == syntax.OpLiteral {
			folded := unicode.ToLower(unicode.ToUpper(tree.Rune[0]))
			for _, entry := range caseMappings() {
				if entry.lower == folded {
					extra = append(extra, runeInterval{entry.value, entry.value})
				}
			}
		}
		set = append(set, extra...).normalize()
	}
	return set
}

func (m regexMode) characterClass(s string, depth int) (string, int) {
	set, n := m.readClass(s, depth)
	return set.pattern(), n
}
func (m regexMode) readClass(s string, depth int) (regexSet, int) {
	if depth >= 128 {
		regexError("Nested character classes are too deep")
	}
	var piece strings.Builder
	var current, result regexSet
	negated, first, quoted, intersect := false, true, false, false
	i := 1
	if i < len(s) && s[i] == '^' {
		negated = true
		i++
	}
	flush := func() {
		if piece.Len() != 0 {
			current = append(current, m.classBody(piece.String())...)
			piece.Reset()
		}
	}
	finish := func() {
		flush()
		current = current.normalize()
		if intersect {
			result = result.intersect(current)
		} else {
			result = current
		}
		current = nil
	}
	for i < len(s) {
		if !quoted {
			i += m.skip(s[i:])
			if i == len(s) {
				break
			}
		}
		if !quoted && strings.HasPrefix(s[i:], `\Q`) {
			quoted = true
			i += 2
			continue
		}
		if quoted {
			if strings.HasPrefix(s[i:], `\E`) {
				quoted = false
				i += 2
				continue
			}
			c, n := text16.Decode(s[i:])
			regexLiteralRune(&piece, c)
			i += n
			first = false
			continue
		}
		if s[i] == ']' && !first {
			finish()
			if negated {
				result = result.inverse()
			}
			return result, i + 1
		}
		if !first && strings.HasPrefix(s[i:], "&&") && i+2 < len(s) && s[i+2] != ']' {
			finish()
			intersect = true
			i += 2
			continue
		}
		switch s[i] {
		case '[':
			flush()
			nested, n := m.readClass(s[i:], depth+1)
			current = append(current, nested...)
			i += n
		case '\\':
			n := escapeWidth(s[i:])
			key := s[i+1]
			token := s[i : i+n]
			if key == 'p' || key == 'P' {
				token = m.property(token)
			} else if v := m.shortClass(key); v != "" {
				token = v
			} else if key == 'e' {
				token = `\x1B`
			} else if key == 'c' && n == 3 {
				token = string(rune(s[i+2] ^ 64))
			}
			if strings.HasPrefix(token, "[") {
				flush()
				inner := token[1 : len(token)-1]
				negative := strings.HasPrefix(inner, "^")
				part := (regexMode{}).classBody(strings.TrimPrefix(inner, "^"))
				if negative {
					part = part.inverse()
				}
				current = append(current, part...)
			} else {
				piece.WriteString(token)
			}
			i += n
		case ']', '^':
			regexLiteralRune(&piece, rune(s[i]))
			i++
		default:
			c, n := text16.Decode(s[i:])
			if c >= 0xd800 && c <= 0xdfff {
				regexLiteralRune(&piece, c)
			} else {
				piece.WriteString(s[i : i+n])
			}
			i += n
		}
		first = false
	}
	regexError("Unclosed character class")
	return nil, 0
}

func tableClass(t *unicode.RangeTable) string {
	var out strings.Builder
	add := func(lo, hi, step rune) {
		if step == 1 {
			regexLiteralRune(&out, lo)
			if hi != lo {
				out.WriteByte('-')
				regexLiteralRune(&out, hi)
			}
		} else {
			for ch := lo; ch <= hi; ch += step {
				regexLiteralRune(&out, ch)
			}
		}
	}
	for _, r := range t.R16 {
		add(rune(r.Lo), rune(r.Hi), rune(r.Stride))
	}
	for _, r := range t.R32 {
		add(rune(r.Lo), rune(r.Hi), rune(r.Stride))
	}
	return out.String()
}

var asciiPOSIX = map[string]string{
	"lower": "a-z", "upper": "A-Z", "ascii": `\x00-\x7f`, "alpha": "a-zA-Z", "digit": "0-9", "alnum": "a-zA-Z0-9",
	"punct": `\x21-\x2f\x3a-\x40\x5b-\x60\x7b-\x7e`, "graph": `\x21-\x7e`, "print": `\x20-\x7e`,
	"blank": `\x20\x09`, "cntrl": `\x00-\x1f\x7f`, "xdigit": "0-9a-fA-F", "space": javaSpace,
}
var unicodePOSIX = map[string]string{
	"lower": `\p{Ll}`, "upper": `\p{Lu}`, "alpha": `\p{L}\p{Nl}`, "digit": `\p{Nd}`,
	"alnum": `\p{L}\p{Nl}\p{Nd}`, "punct": `\p{P}`, "blank": `\p{Zs}\x09`,
	"cntrl": `\p{Cc}`, "xdigit": `\p{Nd}a-fA-F\x{ff21}-\x{ff26}\x{ff41}-\x{ff46}`, "space": unicodeSpace,
}

var propertySeparator = strings.NewReplacer("_", "", "-", "", " ", "")
var normalizedProperties = sync.OnceValue(func() map[string]string {
	properties := make(map[string]string)
	for _, source := range []map[string]*unicode.RangeTable{unicode.Categories, unicode.Scripts, unicode.Properties} {
		for name := range source {
			properties[propertyKey(name)] = name
		}
	}
	return properties
})

func propertyKey(s string) string {
	return propertySeparator.Replace(strings.ToLower(s))
}
func (m regexMode) property(token string) string {
	if len(token) < 3 {
		regexError("Incomplete property escape")
	}
	raw := strings.TrimSuffix(strings.TrimPrefix(token[2:], "{"), "}")
	key := propertyKey(raw)
	body := asciiPOSIX[key]
	if m.classes && unicodePOSIX[key] != "" {
		body = unicodePOSIX[key]
	}
	if m.fold && (key == "upper" || key == "lower") {
		if m.classes {
			body = `\p{Lu}\p{Ll}\p{Lt}`
		} else {
			body = "A-Za-z"
		}
	}
	if body == "" {
		name := key
		for _, prefix := range []string{"is", "java", "sc=", "script=", "gc=", "generalcategory="} {
			if strings.HasPrefix(name, prefix) {
				name = strings.TrimPrefix(name, prefix)
				break
			}
		}
		if m.fold && (name == "lu" || name == "ll" || name == "lt" || name == "uppercase" || name == "lowercase" || name == "titlecase") {
			name = "casedletter"
		}
		switch name {
		case "casedletter":
			body = `\p{Lu}\p{Ll}\p{Lt}`
		case "titlecase":
			body = `\p{Lt}`
		case "all":
			body = `\x00-\x{10ffff}`
		case "punctuation":
			body = `\p{P}`
		case "control":
			body = `\p{Cc}`
		case "isocontrol":
			body = `\x00-\x1f\x7f-\x9f`
		case "mirrored":
			body = mirroredRunes
		case "noncharactercodepoint":
			body = tableClass(unicode.Noncharacter_Code_Point)
		case "hexdigit":
			body = `0-9a-fA-F\x{ff10}-\x{ff19}\x{ff21}-\x{ff26}\x{ff41}-\x{ff46}`
		case "assigned", "defined":
			body = `\p{L}\p{N}\p{Z}\p{P}\p{M}\p{S}\p{Cc}\p{Cf}\p{Cs}\p{Co}`
		case "letter":
			body = `\p{L}`
		case "letterordigit":
			body = `\p{L}\p{Nd}`
		case "digit":
			body = `\p{Nd}`
		case "upper", "uppercase":
			body = `\p{Lu}` + tableClass(unicode.Other_Uppercase)
		case "lower", "lowercase":
			body = `\p{Ll}` + tableClass(unicode.Other_Lowercase)
		case "alphabetic":
			body = `\p{L}\p{Nl}` + tableClass(unicode.Other_Alphabetic)
		case "whitespace":
			body = unicodeSpace
			if key == "javawhitespace" {
				body = `\x09-\x0D\x1c-\x20\x{1680}\x{2000}-\x{2006}\x{2008}-\x{200A}\x{2028}\x{2029}\x{205F}\x{3000}`
			}
		case "spacechar":
			body = `\p{Z}`
		default:
			if k := normalizedProperties()[name]; k != "" {
				if table := unicode.Properties[k]; table != nil {
					body = tableClass(table)
				} else {
					body = `\p{` + k + "}"
				}
			}
			for _, prefix := range []string{"in", "blk=", "block="} {
				if strings.HasPrefix(key, prefix) {
					if pair, ok := regexBlocks[strings.TrimPrefix(key, prefix)]; ok {
						body = regexSet{{pair[0], pair[1]}}.pattern()
						body = body[1 : len(body)-1]
					}
					break
				}
			}
		}
	}
	if body == "" {
		return token
	}
	if token[1] == 'P' {
		body = "^" + body
	}
	return "[" + body + "]"
}
