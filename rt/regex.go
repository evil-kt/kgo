package rt

import (
	"iter"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"unicode"
	"unicode/utf16"
	"unicode/utf8"

	"github.com/evil-kt/kgo/rt/internal/regexvm"
	"github.com/evil-kt/kgo/rt/internal/text16"
)

type RegexOption int

const (
	RegexOptionIgnoreCase RegexOption = iota
	RegexOptionMultiline
	RegexOptionLiteral
	RegexOptionUnixLines
	RegexOptionComments
	RegexOptionDotMatchesAll
	RegexOptionCanonEq
)

func (o RegexOption) String() string {
	return [...]string{"IGNORE_CASE", "MULTILINE", "LITERAL", "UNIX_LINES", "COMMENTS", "DOT_MATCHES_ALL", "CANON_EQ"}[o]
}

type Regex struct {
	checks                       regexChecks
	fallback                     func() (*regexvm.Pattern, error)
	extended                     *regexvm.Pattern
	Pattern                      string
	options                      map[RegexOption]struct{}
	expression, whole, following *regexp.Regexp
}

// String returns the user's pattern, before engine-specific rewrites.
func (r *Regex) String() string { return r.Pattern }

func (r *Regex) Options() *HashSet[RegexOption] {
	out := HashSetOf[RegexOption]()
	for k := RegexOptionIgnoreCase; k <= RegexOptionCanonEq; k++ {
		if _, ok := r.options[k]; ok {
			out.Add(k)
		}
	}
	return out
}
func RegexWithOptions(pattern string, options *HashSet[RegexOption]) *Regex {
	set := make(map[RegexOption]struct{}, options.Len())
	for k := range options.All() {
		set[k] = struct{}{}
	}
	return NewRegex(pattern, set)
}
func RegexWithOption(pattern string, option RegexOption) *Regex {
	return NewRegex(pattern, map[RegexOption]struct{}{option: {}})
}
func regexError(text string) { panic(NewIllegalArgumentException(Ptr(text), nil)) }
func regexCompile(text string) *regexp.Regexp {
	re, err := regexp.Compile(text)
	if err != nil {
		regexError(err.Error())
	}
	return re
}
func (r *Regex) needsVM(s string) bool {
	if r.extended != nil || !utf8.ValidString(s) {
		return true
	}
	if r.checks == 0 {
		return false
	}
	if r.checks&checkLineStarts != 0 && (s == "" || strings.HasSuffix(s, "\n")) {
		return true
	}
	if r.checks&checkFinalLF != 0 && strings.HasSuffix(s, "\n") {
		return true
	}
	if r.checks&checkFinalUnicode != 0 {
		final, _ := utf8.DecodeLastRuneInString(s)
		if strings.ContainsRune("\r\u0085\u2028\u2029", final) {
			return true
		}
	}
	if r.checks&checkUnicodeLines != 0 && strings.ContainsAny(s, "\r\u0085\u2028\u2029") {
		return true
	}
	return r.checks&checkWordMarks != 0 && strings.IndexFunc(s, func(c rune) bool {
		return c >= 128 && unicode.Is(unicode.Mn, c)
	}) >= 0
}
func NewRegex(pattern string, opts map[RegexOption]struct{}) *Regex {
	source, mode, checks := rewriteRegex(pattern, opts)
	r := &Regex{Pattern: pattern, options: mode.options(), checks: checks}
	normalized, needsReferences := prepareRegex(source)
	r.fallback = sync.OnceValues(func() (*regexvm.Pattern, error) { return regexvm.Compile(normalized) })
	fast := normalized
	if checks != 0 {
		fast = fastAnchors.Replace(normalized)
	}
	expr, err := regexp.Compile(fast)
	if needsReferences || err != nil {
		vm, failure := r.fallback()
		if failure != nil {
			regexError(failure.Error())
		}
		r.extended = vm
		return r
	}
	r.expression = expr
	pattern = fast
	r.whole = regexCompile("\\A(?:" + pattern + ")\\z")
	// Preserve previous-rune context for anchors and word boundaries when
	// searching from a nonzero offset. Capture group one is the actual match.
	r.following = regexCompile("(?s)\\A.(.*?)(?-s:(" + pattern + "))")
	return r
}
func EscapeRegex(s string) string { return "\\Q" + strings.ReplaceAll(s, "\\E", "\\E\\\\E\\Q") + "\\E" }
func EscapeReplacement(s string) string {
	return strings.NewReplacer("\\", "\\\\", "$", "\\$").Replace(s)
}

type MatchGroup struct {
	Value string
	Range *IntRange
}

func (g *MatchGroup) String() string {
	return "MatchGroup(value=" + g.Value + ", range=" + g.Range.String() + ")"
}
func (g *MatchGroup) Equals(o any) bool {
	x, ok := o.(*MatchGroup)
	return ok && x != nil && g.Value == x.Value && g.Range.Equals(x.Range)
}

type RegexMatch struct {
	half       bool
	vmInput    *regexvm.Input
	re         *Regex
	input      string
	groups     []*MatchGroup
	begin, end int
}
type MatchGroups struct{ m *RegexMatch }

func (g *MatchGroups) Size() int { return len(g.m.groups) }
func (g *MatchGroups) Get(n int) *MatchGroup {
	if n < 0 || n >= g.Size() {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return g.m.groups[n]
}
func (g *MatchGroups) Named(name string) *MatchGroup {
	var n int
	if vm := g.m.re.extended; vm != nil {
		n = vm.SubexpIndex(name)
	} else {
		n = g.m.re.expression.SubexpIndex(name)
	}
	if n < 0 {
		regexError("No group with name " + name)
	}
	return g.Get(n)
}
func (g *MatchGroups) Iterator() Iterator[*MatchGroup] { return ArrayIterator(g.m.groups) }
func (m *RegexMatch) Groups() *MatchGroups             { return &MatchGroups{m} }
func (m *RegexMatch) Part(i int) string {
	g := m.Groups().Get(i)
	if g == nil {
		return ""
	}
	return g.Value
}
func (m *RegexMatch) Range() *IntRange { return m.groups[0].Range }
func (m *RegexMatch) GroupValues() []string {
	out := make([]string, len(m.groups))
	for i := range out {
		out[i] = m.Part(i)
	}
	return out
}
func (m *RegexMatch) Next() *RegexMatch {
	next := m.end
	at := m.Range().Last + 1
	if next == m.begin {
		if next == len(m.input) {
			return nil
		}
		// Empty Kotlin matches advance by one UTF-16 code unit. A later
		// search can therefore begin at a pair's low surrogate.
		c, n := text16.Decode(m.input[next:])
		if m.half {
			return m.re.advance(m.input, m.vmInput, next+n, at+1, false)
		}
		if c > 0xffff {
			high, low := utf16.EncodeRune(c)
			left := text16.Char(high)
			split := m.input[:next] + left + text16.Char(low) + m.input[next+n:]
			return m.re.search(split, next+len(left), at+1, false)
		}
		next += n
		at++
	}
	return m.re.advance(m.input, m.vmInput, next, at, false)
}
func (r *Regex) search(s string, offset, index int, entire bool) *RegexMatch {
	var decoded *regexvm.Input
	if r.needsVM(s) {
		decoded = regexvm.Decode(s)
	}
	return r.advance(s, decoded, offset, index, entire)
}
func (r *Regex) advance(s string, decoded *regexvm.Input, offset, index int, entire bool) *RegexMatch {
	var pairs []int
	split := -1
	base := offset
	if decoded != nil {
		vm, err := r.fallback()
		if err != nil {
			regexError(err.Error())
		}
		pairs, split, err = vm.SearchUTF16(decoded, offset, entire)
		if err != nil {
			regexError(err.Error())
		}
		base = 0
	} else if entire {
		pairs = r.whole.FindStringSubmatchIndex(s)
	} else if offset == 0 {
		pairs = r.expression.FindStringSubmatchIndex(s)
	} else {
		_, width := utf8.DecodeLastRuneInString(s[:offset])
		base -= width
		pairs = r.following.FindStringSubmatchIndex(s[base:])
		if pairs != nil {
			pairs = pairs[4:]
		}
	}
	if pairs == nil {
		return nil
	}
	begin, end := base+pairs[0], base+pairs[1]
	match := &RegexMatch{half: begin == split, re: r, input: s, vmInput: decoded, begin: begin, end: end, groups: make([]*MatchGroup, len(pairs)/2)}
	for j := range match.groups {
		if pairs[2*j] < 0 {
			continue
		}
		a, b := base+pairs[2*j], base+pairs[2*j+1]
		first := index
		if a >= offset {
			first += text16.Length(s[offset:a])
		} else {
			first -= text16.Length(s[a:offset])
		}
		value := s[a:b]
		if a == split {
			first++
			if b > a {
				ch, width := utf8.DecodeRuneInString(value)
				_, low := utf16.EncodeRune(ch)
				value = text16.Char(low) + value[width:]
			}
		} else if b == split {
			ch, _ := utf8.DecodeRuneInString(s[b:])
			high, _ := utf16.EncodeRune(ch)
			value += text16.Char(high)
		}
		match.groups[j] = &MatchGroup{Value: value, Range: NewRange[int, int](first, first+text16.Length(value)-1)}
	}
	return match
}
func (r *Regex) Entire(s string) *RegexMatch { return r.search(s, 0, 0, true) }
func (r *Regex) Matches(s string) bool {
	if r.needsVM(s) {
		return r.Entire(s) != nil
	}
	return r.whole.MatchString(s)
}
func (r *Regex) Contains(s string) bool {
	if r.needsVM(s) {
		return r.Find(s, 0) != nil
	}
	return r.expression.MatchString(s)
}
func (r *Regex) Find(s string, start int) *RegexMatch {
	if start < 0 {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	if start == 0 {
		return r.search(s, 0, 0, false)
	}
	units := text16.Units(s)
	if start > len(units) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	before := text16.Text(units[:start])
	if start > 0 && start < len(units) && units[start] >= 0xdc00 && units[start] <= 0xdfff && units[start-1] >= 0xd800 && units[start-1] < 0xdc00 {
		s = before + text16.Text(units[start:])
	}
	return r.search(s, len(before), start, false)
}
func (r *Regex) At(s string, index int) *RegexMatch {
	m := r.Find(s, index)
	if m != nil && m.Range().Start == index {
		return m
	}
	return nil
}
func (r *Regex) All(s string, start int) iter.Seq[*RegexMatch] {
	if start < 0 || start > text16.Length(s) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return func(yield func(*RegexMatch) bool) {
		for m := r.Find(s, start); m != nil; m = m.Next() {
			if !yield(m) {
				return
			}
		}
	}
}
func (m *RegexMatch) expand(raw string) string {
	var b strings.Builder
	for len(raw) > 0 {
		c := raw[0]
		raw = raw[1:]
		switch c {
		case '\\':
			if raw == "" {
				regexError("Missing escaped character")
			}
			b.WriteByte(raw[0])
			raw = raw[1:]
		case '$':
			if raw == "" {
				regexError("Missing group index")
			}
			if raw[0] == '{' {
				end := strings.IndexByte(raw, '}')
				if end < 0 {
					regexError("Unclosed group name")
				}
				if g := m.Groups().Named(raw[1:end]); g != nil {
					b.WriteString(g.Value)
				}
				raw = raw[end+1:]
				continue
			}
			if raw[0] < '0' || raw[0] > '9' {
				regexError("Expected group index")
			}
			index := int(raw[0] - '0')
			raw = raw[1:]
			for len(raw) > 0 && raw[0] >= '0' && raw[0] <= '9' {
				n := index*10 + int(raw[0]-'0')
				if n >= len(m.groups) {
					break
				}
				index = n
				raw = raw[1:]
			}
			if index >= len(m.groups) {
				panic(NewIndexOutOfBoundsException(Ptr("No group "+strconv.Itoa(index)), nil))
			}
			b.WriteString(m.Part(index))
		default:
			b.WriteByte(c)
		}
	}
	return b.String()
}
func (r *Regex) replace(s string, transform func(*RegexMatch) string, first bool) string {
	var b strings.Builder
	offset := 0
	units := text16.Units(s)
	for m := range r.All(s, 0) {
		b.WriteString(text16.Text(units[offset:m.Range().Start]))
		b.WriteString(transform(m))
		offset = m.Range().Last + 1
		if first {
			break
		}
	}
	b.WriteString(text16.Text(units[offset:]))
	text := b.String()
	if !utf8.ValidString(text) {
		return text16.Text(text16.Units(text))
	}
	return text
}
func (r *Regex) Replace(s, raw string, first bool) string {
	return r.replace(s, func(m *RegexMatch) string { return m.expand(raw) }, first)
}
func (r *Regex) Transform(s string, fn func(*RegexMatch) string) string {
	return r.replace(s, fn, false)
}
func (r *Regex) SplitSeq(s string, limit int) iter.Seq[string] {
	if limit < 0 {
		regexError("Limit must be non-negative")
	}
	return func(yield func(string) bool) {
		if limit == 1 {
			yield(s)
			return
		}
		previous, n := 0, 0
		units := text16.Units(s)
		for m := range r.All(s, 0) {
			if !yield(text16.Text(units[previous:m.Range().Start])) {
				return
			}
			previous = m.Range().Last + 1
			n++
			if n == limit-1 {
				break
			}
		}
		yield(text16.Text(units[previous:]))
	}
}
func (r *Regex) Split(s string, limit int) []string { return SeqToList(r.SplitSeq(s, limit)) }

func TransformRegex[C any](r *Regex, s string, fn func(*RegexMatch) C) string {
	return r.replace(s, func(m *RegexMatch) string { return SequenceText(fn(m)) }, false)
}
