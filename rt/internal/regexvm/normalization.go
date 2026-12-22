package regexvm

import (
	"regexp/syntax"
	"sort"
	"sync"
	"unicode"
	"unicode/utf8"
)

// UAX #15, canonical normalization. Hangul syllables have an algorithmic
// decomposition, separate from the pairs in UnicodeData.txt.
const (
	hangulBase    = 0xac00
	initialBase   = 0x1100
	vowelBase     = 0x1161
	finalBase     = 0x11a7
	initialCount  = 19
	vowelCount    = 21
	finalCount    = 28
	syllableCount = initialCount * vowelCount * finalCount
	excludedPair  = 0x200000
)

var canonicalPairs = sync.OnceValue(func() map[[2]rune]rune {
	result := make(map[[2]rune]rune)
	for value, pair := range canonicalParts {
		if pair[1] != 0 && pair[1]&excludedPair == 0 {
			result[pair] = value
		}
	}
	return result
})

func decompose(out []rune, r rune) []rune {
	if r >= hangulBase && r < hangulBase+syllableCount {
		pos := r - hangulBase
		out = append(out, initialBase+pos/(vowelCount*finalCount), vowelBase+(pos/finalCount)%vowelCount)
		if c := pos % finalCount; c != 0 {
			out = append(out, finalBase+c)
		}
		return out
	}
	pair, ok := canonicalParts[r]
	if !ok {
		return append(out, r)
	}
	out = decompose(out, pair[0])
	if pair[1] != 0 {
		out = decompose(out, pair[1]&^excludedPair)
	}
	return out
}
func orderMarks(text []rune) {
	for i := 0; i < len(text); {
		if combiningClass[text[i]] == 0 {
			i++
			continue
		}
		start := i
		for i < len(text) && combiningClass[text[i]] != 0 {
			i++
		}
		group := text[start:i]
		if len(group) > 1 {
			sort.SliceStable(group, func(a, b int) bool { return combiningClass[group[a]] < combiningClass[group[b]] })
		}
	}
}
func nfd(text []rune) []rune {
	out := make([]rune, 0, len(text))
	for _, r := range text {
		out = decompose(out, r)
	}
	orderMarks(out)
	return out
}
func composePair(a, b rune) (rune, bool) {
	if a >= initialBase && a < initialBase+initialCount && b >= vowelBase && b < vowelBase+vowelCount {
		return hangulBase + ((a-initialBase)*vowelCount+(b-vowelBase))*finalCount, true
	}
	if a >= hangulBase && a < hangulBase+syllableCount && (a-hangulBase)%finalCount == 0 && b > finalBase && b < finalBase+finalCount {
		return a + b - finalBase, true
	}
	ch, ok := canonicalPairs()[[2]rune{a, b}]
	return ch, ok
}
func nfc(text []rune) []rune {
	data := nfd(text)
	out := data[:0]
	starter := -1
	var previous byte
	for _, r := range data {
		current := combiningClass[r]
		if starter >= 0 && (previous == 0 || previous < current) {
			if ch, ok := composePair(out[starter], r); ok {
				out[starter] = ch
				continue
			}
		}
		if current == 0 {
			starter = len(out)
		}
		previous = current
		out = append(out, r)
	}
	return out
}

// CanonicalPrefix finds a combining sequence without absorbing adjacent
// regex operators. Reading only one segment keeps long literal runs linear.
func CanonicalPrefix(s string) (string, int) {
	first, width := utf8.DecodeRuneInString(s)
	if width == 0 || first == utf8.RuneError && width == 1 {
		return "", 0
	}
	n := width
	last := first
	for n < len(s) {
		ch, w := utf8.DecodeRuneInString(s[n:])
		if combiningClass[ch] == 0 {
			v, ok := composePair(last, ch)
			if !ok {
				break
			}
			last = v
		}
		n += w
	}
	if n == width {
		if _, ok := canonicalParts[first]; !ok && (first < hangulBase || first >= hangulBase+syllableCount) {
			return "", 0
		}
	}
	return string(nfd([]rune(s[:n]))), n
}

func (c *cursor) matchCanonical(pos int, target []rune, fold bool) (int, bool) {
	if len(target) == 0 {
		return pos, false
	}
	if c.work -= len(target); c.work < 0 {
		c.exhausted = true
		return pos, false
	}
	end := pos
	units := make([]rune, 0, len(target))
	for end < len(c.text) && len(units) < len(target) {
		ch := c.at(end)
		if !fold && canonicalAlias(ch) {
			return pos, false
		}
		units = decompose(units, ch)
		end++
	}
	if len(units) != len(target) {
		return pos, false
	}
	orderMarks(units)
	for i, ch := range units {
		if ch != target[i] && (!fold || unicode.ToUpper(ch) != unicode.ToUpper(target[i])) {
			return pos, false
		}
	}
	return end, true
}

// A canonical class still represents one character. Compare a normalized
// prefix of the grapheme and retain the original input coordinates for
// groups. Unicode 15.1 decomposes a single scalar into at most four scalars.
func (c *cursor) matchCanonicalClass(program *syntax.Prog, pos int, dot bool) (int, bool) {
	if pos >= len(c.text) {
		return pos, false
	}
	match := func(ch rune) bool {
		inst := program.Inst[program.Start]
		switch inst.Op {
		case syntax.InstRune, syntax.InstRune1:
			return inst.MatchRune(ch)
		case syntax.InstRuneAny:
			return true
		case syntax.InstRuneAnyNotNL:
			return ch != '\n'
		}
		return false
	}
	if pos == c.low {
		return pos + 1, match(c.at(pos))
	}
	end := nextGrapheme(c.text[:min(len(c.text), pos+4)], pos)
	if end == pos+1 {
		return end, match(c.text[pos])
	}
	if dot {
		return pos, false
	}
	for ; end > pos+1; end-- {
		plain := nfc(c.text[pos:end])
		if len(plain) == 1 && match(plain[0]) {
			return end, true
		}
	}
	return pos, false
}

// Singleton decompositions and excluded pairs can be matched as written,
// but canonical composition cannot synthesize them from another spelling.
func canonicalAlias(ch rune) bool {
	pair, ok := canonicalParts[ch]
	return ok && (pair[1] == 0 || pair[1]&excludedPair != 0)
}
func HasCanonicalAlias(s string) bool {
	for _, ch := range s {
		if canonicalAlias(ch) {
			return true
		}
	}
	return false
}
