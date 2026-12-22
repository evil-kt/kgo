// Package regexvm implements lookaround and backreferences on top of
// regexp/syntax instructions. Ordinary patterns stay on Go's regexp engine.
package regexvm

import (
	"fmt"
	"regexp/syntax"
	"slices"
	"strconv"
	"strings"
	"sync"
	"unicode"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

type extension struct {
	canonical   []rune
	kind        string
	index       int
	name        string
	insensitive bool
	program     *syntax.Prog
}
type Pattern struct {
	unitSearch bool
	code       *syntax.Prog
	extensions map[int]extension
	positions  map[int]int
	names      map[string]int
	count      int
}

func (p *Pattern) SubexpIndex(name string) int {
	n, ok := p.names[name]
	if !ok {
		return -1
	}
	return n
}

// Parse extended constructs as uniquely named captures, allowing the Go
// parser to handle nesting, escapes, character classes and flags.
func expand(s string) (string, map[string]extension) {
	var b strings.Builder
	marks := map[string]extension{}
	prefix := "KgoSyntax"
	for strings.Contains(s, prefix) {
		prefix += "_"
	}
	mark := func(ext extension) {
		key := prefix + strconv.Itoa(len(marks))
		marks[key] = ext
		b.WriteString("(?P<" + key + ">")
	}
	inside, quoted := false, false
	for i := 0; i < len(s); {
		c := s[i]
		if c == '\\' && i+1 < len(s) {
			x := s[i+1]
			if !inside && !quoted {
				if x >= '1' && x <= '9' {
					j := i + 2
					for j < len(s) && s[j] >= '0' && s[j] <= '9' {
						j++
					}
					idx, _ := strconv.Atoi(s[i+1 : j])
					mark(extension{kind: "reference", index: idx})
					b.WriteByte(')')
					i = j
					continue
				}
				if x == 'k' && strings.HasPrefix(s[i+2:], "<") {
					j := strings.IndexByte(s[i+3:], '>')
					if j >= 0 {
						mark(extension{kind: "reference", name: s[i+3 : i+3+j]})
						b.WriteByte(')')
						i += 4 + j
						continue
					}
				}
				if x == 'Q' {
					quoted = true
				}
			} else if quoted && x == 'E' {
				quoted = false
			}
			b.WriteString(s[i : i+2])
			i += 2
			continue
		}
		if !quoted {
			if c == '[' {
				inside = true
			}
			if c == ']' {
				inside = false
			}
			if !inside && c == '(' && i+2 < len(s) && s[i+1] == '?' {
				if s[i+2] == '@' {
					if end := strings.IndexByte(s[i+3:], ')'); end > 0 {
						mark(extension{kind: "@" + s[i+3:i+3+end]})
						b.WriteByte(')')
						i += 4 + end
						continue
					}
				}
				kind := ""
				for _, name := range []string{"<=", "<!", "=", "!", ">", "~L", "~F", "~C", "~D"} {
					if strings.HasPrefix(s[i+2:], name) {
						kind = name
						break
					}
				}
				if kind != "" {
					mark(extension{kind: kind})
					i += 2 + len(kind)
					continue
				}
			}
		}
		b.WriteByte(c)
		i++
	}
	return b.String(), marks
}

func Compile(source string) (*Pattern, error) {
	expanded, marks := expand(source)
	parsed, err := syntax.Parse(expanded, syntax.Perl)
	if err != nil {
		return nil, err
	}
	p := &Pattern{names: map[string]int{}, extensions: map[int]extension{}, positions: map[int]int{}}
	names := parsed.CapNames()
	for i, name := range names {
		if i == 0 {
			continue
		}
		if _, internal := marks[name]; internal {
			continue
		}
		p.count++
		p.positions[i] = p.count
		if name != "" {
			p.names[name] = p.count
		}
	}
	if p.count > 1024 {
		return nil, fmt.Errorf("too many captures")
	}
	var lower func(*syntax.Regexp, int) error
	lower = func(r *syntax.Regexp, depth int) error {
		if depth > 512 {
			return fmt.Errorf("pattern nesting too deep")
		}
		for _, child := range r.Sub {
			if err := lower(child, depth+1); err != nil {
				return err
			}
		}
		if r.Op != syntax.OpCapture {
			return nil
		}
		ext, special := marks[r.Name]
		if !special {
			return nil
		}
		if ext.kind == "~L" || ext.kind == "~F" {
			if r.Sub[0].Op != syntax.OpLiteral {
				return fmt.Errorf("invalid canonical literal")
			}
			ext.canonical = r.Sub[0].Rune
			ext.insensitive = ext.kind == "~F"
		} else if ext.kind == "reference" {
			if ext.name != "" {
				ext.index = p.SubexpIndex(ext.name)
			}
			if ext.index <= 0 || ext.index > p.count {
				return fmt.Errorf("invalid group reference")
			}
			ext.insensitive = r.Flags&syntax.FoldCase != 0
		} else {
			code, err := syntax.Compile(r.Sub[0].Simplify())
			if err != nil {
				return err
			}
			ext.program = code
		}
		if ext.kind == "@cluster" || ext.kind == "~C" || ext.kind == "~D" {
			p.unitSearch = true
		}
		p.extensions[r.Cap] = ext
		r.Sub = []*syntax.Regexp{{Op: syntax.OpEmptyMatch}}
		return nil
	}
	if err := lower(parsed, 0); err != nil {
		return nil, err
	}
	p.code, err = syntax.Compile(parsed.Simplify())
	if err != nil {
		return nil, err
	}
	return p, nil
}

type cursor struct {
	low       int
	input     *Input
	start     int
	text      []rune
	work      int
	slots     int
	pattern   *Pattern
	exhausted bool
}
type state struct {
	pc, at, zero int
	captures     []int
}

// During a UTF-16 search the first position of a candidate may be
// the low half of a supplementary scalar. Keep this state per search;
// Input can be shared by concurrent iterators.
func (c *cursor) at(i int) rune {
	if i == c.low {
		return 0xdc00 | ((c.text[i] - 0x10000) & 0x3ff)
	}
	return c.text[i]
}

func (c *cursor) consume(x extension, pos int, groups []int) (int, []int, bool) {
	if x.canonical != nil {
		end, ok := c.matchCanonical(pos, x.canonical, x.insensitive)
		return end, groups, ok
	}
	if x.kind == "~C" || x.kind == "~D" {
		end, ok := c.matchCanonicalClass(x.program, pos, x.kind == "~D")
		return end, groups, ok
	}
	if x.kind == "@cluster" {
		if pos == c.low {
			return pos + 1, groups, true
		}
		end := nextGrapheme(c.text, pos)
		c.work -= end - pos
		if c.work < 0 {
			c.exhausted = true
			return pos, groups, false
		}
		return end, groups, end > pos
	}
	if strings.HasPrefix(x.kind, "@") {
		return pos, groups, c.assertion(x.kind[1:], pos)
	}
	switch x.kind {
	case "reference":
		i, j := groups[2*x.index], groups[2*x.index+1]
		if i < 0 || j < i || j-i > len(c.text)-pos {
			return pos, groups, false
		}
		for k := i; k < j; k++ {
			r := c.at(k)
			c.work--
			if c.work < 0 {
				c.exhausted = true
				return pos, groups, false
			}
			if v := c.at(pos); v != r && (!x.insensitive || unicode.ToUpper(v) != unicode.ToUpper(r)) {
				return pos, groups, false
			}
			pos++
		}
		return pos, groups, true
	case "<=", "<!":
		for i := pos; i >= 0 && !c.exhausted; i-- {
			_, nested, ok := c.run(x.program, i, pos, slices.Clone(groups))
			if ok {
				return pos, nested, x.kind == "<="
			}
		}
		return pos, groups, x.kind == "<!"
	default:
		end, nested, ok := c.run(x.program, pos, -1, slices.Clone(groups))
		if x.kind == "!" {
			return pos, groups, !ok
		}
		if x.kind == "=" {
			return pos, nested, ok
		}
		return end, nested, ok
	}
}

// Follow the preferred branch first and retain the alternative with its
// capture snapshot. Limit total instructions and pending capture memory.
func (c *cursor) run(prog *syntax.Prog, start, mustEnd int, groups []int) (int, []int, bool) {
	s := state{pc: prog.Start, at: start, captures: groups}
	var stack []state
	defer func() { c.slots -= len(stack) * len(groups) }()
	for !c.exhausted {
		c.work--
		if c.work < 0 {
			c.exhausted = true
			break
		}
		ins := prog.Inst[s.pc]
		s.pc = int(ins.Out)
		old := s.at
		ok := true
		switch ins.Op {
		case syntax.InstFail:
			ok = false
		case syntax.InstMatch:
			if mustEnd < 0 || s.at == mustEnd {
				return s.at, s.captures, true
			}
			ok = false
		case syntax.InstNop:
		case syntax.InstAlt, syntax.InstAltMatch:
			if c.slots+len(groups) > 1<<20 {
				c.exhausted = true
				break
			}
			c.slots += len(groups)
			stack = append(stack, state{int(ins.Arg), s.at, s.zero, slices.Clone(s.captures)})
		case syntax.InstEmptyWidth:
			left, right := rune(-1), rune(-1)
			if s.at > 0 {
				left = c.at(s.at - 1)
			}
			if s.at < len(c.text) {
				right = c.at(s.at)
			}
			require := syntax.EmptyOp(ins.Arg)
			ok = syntax.EmptyOpContext(left, right)&require == require
		case syntax.InstCapture:
			n := int(ins.Arg) / 2
			if ext, found := c.pattern.extensions[n]; found {
				if ins.Arg%2 == 0 {
					s.at, s.captures, ok = c.consume(ext, s.at, s.captures)
				}
			} else if slot, present := c.pattern.positions[n]; present {
				s.captures[slot*2+int(ins.Arg%2)] = s.at
			}
		case syntax.InstRune, syntax.InstRune1, syntax.InstRuneAny, syntax.InstRuneAnyNotNL:
			if s.at >= len(c.text) {
				ok = false
				break
			}
			x := c.at(s.at)
			ok = ins.Op == syntax.InstRuneAny || (ins.Op == syntax.InstRuneAnyNotNL && x != '\n') || ins.MatchRune(x)
			if ok {
				s.at++
			}
		default:
			ok = false
		}
		if old == s.at {
			s.zero++
		} else {
			s.zero = 0
		}
		if !ok || s.zero > len(prog.Inst)*2+1 {
			n := len(stack) - 1
			if n < 0 {
				break
			}
			s = stack[n]
			stack[n] = state{}
			stack = stack[:n]
			c.slots -= len(groups)
		}
	}
	return start, nil, false
}

// Input is immutable and shared by successive findAll matches. Decode
// with Kotlin's text rules so an unpaired surrogate is one position.
type Input struct {
	boundaryOnce  sync.Once
	firstBoundary int
	text          []rune
	starts        []int
}

func Decode(s string) *Input {
	input := &Input{}
	for i := 0; i < len(s); {
		r, width := text16.Decode(s[i:])
		input.text = append(input.text, r)
		input.starts = append(input.starts, i)
		i += width
	}
	input.starts = append(input.starts, len(s))
	return input
}
func (p *Pattern) Find(s string, offset int, whole bool) ([]int, error) {
	return p.Search(Decode(s), offset, whole)
}
func (p *Pattern) Search(input *Input, offset int, whole bool) ([]int, error) {
	pairs, _, err := p.search(input, offset, whole, false)
	return pairs, err
}

// SearchUTF16 returns original byte offsets plus a split position, or -1.
// The latter denotes a match that started on the second UTF-16 code unit.
func (p *Pattern) SearchUTF16(input *Input, offset int, whole bool) ([]int, int, error) {
	return p.search(input, offset, whole, p.unitSearch && !whole)
}
func (p *Pattern) search(input *Input, offset int, whole, unitSearch bool) ([]int, int, error) {
	c := cursor{input: input, pattern: p, work: 4_000_000, text: input.text}
	starts := input.starts
	first, _ := slices.BinarySearch(starts, offset)
	c.start = first
	last, end := len(c.text), -1
	if whole {
		last = first
		end = len(c.text)
	}
	groups := make([]int, 2*(1+p.count))
	attempt := func(i int) (int, []int, bool) {
		for j := range groups {
			groups[j] = -1
		}
		return c.run(p.code, i, end, groups)
	}
	for i := first; i <= last; i++ {
		c.low = -1
		stop, captures, ok := attempt(i)
		if !ok && !c.exhausted && unitSearch && i < len(c.text) && c.text[i] > 0xffff {
			c.low = i
			stop, captures, ok = attempt(i)
		}
		if c.exhausted {
			return nil, -1, fmt.Errorf("regular expression exceeded work limit")
		}
		if !ok {
			continue
		}
		captures[0], captures[1] = i, stop
		for j, k := range captures {
			if k >= 0 {
				captures[j] = starts[k]
			}
		}
		split := -1
		if c.low >= 0 {
			split = starts[c.low]
		}
		return captures, split, nil
	}
	return nil, -1, nil
}
