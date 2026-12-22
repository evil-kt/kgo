package rt

import (
	"math"
	"strconv"
	"unicode"
	"unicode/utf16"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

// A code point includes unpaired surrogate values. Logical indexes into
// Kotlin Strings and CharArrays are always UTF-16 code-unit offsets.
type CodePoint int

const MaxCodePoint CodePoint = unicode.MaxRune

func NewCodePoint(code int) CodePoint {
	if code < 0 || code > unicode.MaxRune {
		panic(NewIllegalArgumentException(Ptr("Invalid code point: "+strconv.Itoa(code)), nil))
	}
	return CodePoint(code)
}
func WrapCodePoint(code int) CodePoint {
	const size = unicode.MaxRune + 1
	code %= size
	if code < 0 {
		code += size
	}
	return CodePoint(code)
}
func (p CodePoint) Size() int {
	if p > 0xffff {
		return 2
	}
	return 1
}
func (p CodePoint) Single() rune {
	if p > 0xffff {
		panic(NewIllegalArgumentException(Ptr("Expected a basic code point"), nil))
	}
	return rune(p)
}
func (p CodePoint) Chars() []rune {
	if p <= 0xffff {
		return []rune{rune(p)}
	}
	a, b := utf16.EncodeRune(rune(p))
	return []rune{a, b}
}
func IsSurrogatePair(a, b rune) bool { return a >= 0xd800 && a <= 0xdbff && b >= 0xdc00 && b <= 0xdfff }
func DecodeSurrogatePair(a, b rune) CodePoint {
	if !IsSurrogatePair(a, b) {
		panic(NewIllegalArgumentException(Ptr("Expected a high and a low surrogate"), nil))
	}
	return CodePoint(utf16.DecodeRune(a, b))
}
func (p CodePoint) Pair() *Pair[rune, rune] {
	if p <= 0xffff {
		panic(NewIllegalArgumentException(Ptr("Expected a supplementary code point"), nil))
	}
	a, b := utf16.EncodeRune(rune(p))
	return &Pair[rune, rune]{a, b}
}
func (p CodePoint) String() string                { return text16.Char(rune(p)) }
func (p CodePoint) HashCode() int                 { return int(p) }
func (p CodePoint) CompareTo(other CodePoint) int { return cmpOrdered(p, other) }
func (p CodePoint) Plus(delta int) CodePoint      { return WrapCodePoint(int(p) + delta) }
func (p CodePoint) Minus(delta int) CodePoint     { return WrapCodePoint(int(p) - delta) }

type PointProgression struct {
	First, Last CodePoint
	Stride      int
	plain       bool
}

func NewPointRange(first, last CodePoint) *PointProgression {
	return &PointProgression{first, last, 1, true}
}
func PointUntil(first, end CodePoint) *PointProgression {
	if end == 0 {
		return NewPointRange(MaxCodePoint, 0)
	}
	return NewPointRange(first, end-1)
}
func PointProgressionFrom(first, last CodePoint, step int) *PointProgression {
	if step == 0 || step == math.MinInt32 {
		panic(NewIllegalArgumentException(Ptr("Invalid progression step"), nil))
	}
	r := ProgressionFrom[int, int](int(first), int(last), step)
	return &PointProgression{first, CodePoint(r.Last), step, false}
}
func (p *PointProgression) Empty() bool {
	if p.Stride > 0 {
		return p.First > p.Last
	}
	return p.First < p.Last
}
func (p *PointProgression) Step(n int) *PointProgression {
	if n <= 0 {
		panic(NewIllegalArgumentException(Ptr("Step must be positive"), nil))
	}
	if p.Stride < 0 {
		n = -n
	}
	return PointProgressionFrom(p.First, p.Last, n)
}
func (p *PointProgression) StartValue() CodePoint   { return p.First }
func (p *PointProgression) EndInclusive() CodePoint { return p.Last }
func (p *PointProgression) Exclusive() CodePoint {
	if p.Last == MaxCodePoint {
		panic(NewIllegalStateException(Ptr("Cannot return the exclusive upper bound of a range that includes MAX_VALUE."), nil))
	}
	return p.Last + 1
}
func (p *PointProgression) Contains(x CodePoint) bool { return p.First <= x && x <= p.Last }
func (p *PointProgression) Random(g RandomSource) CodePoint {
	if p.Empty() {
		panic(NewNoSuchElementException(nil, nil))
	}
	return CodePoint(g.IntRange(int(p.First), int(p.Last)+1))
}
func (p *PointProgression) HashCode() int {
	if p.Empty() {
		return -1
	}
	return HashCombine(HashCombine(int(p.First), int(p.Last)), p.Stride)
}
func (p *PointProgression) Equals(x any) bool {
	q, ok := x.(*PointProgression)
	return ok && q != nil && (p.Empty() && q.Empty() || p.First == q.First && p.Last == q.Last && p.Stride == q.Stride)
}
func (p *PointProgression) String() string {
	if p.plain {
		return p.First.String() + ".." + p.Last.String()
	}
	if p.Stride < 0 {
		return p.First.String() + " downTo " + p.Last.String() + " step " + strconv.Itoa(-p.Stride)
	}
	return p.First.String() + ".." + p.Last.String() + " step " + strconv.Itoa(p.Stride)
}
func (p *PointProgression) Iterator() Iterator[CodePoint] {
	return &pointRangeIterator{p, p.First, !p.Empty()}
}

type pointRangeIterator struct {
	p      *PointProgression
	next   CodePoint
	active bool
}

func (i *pointRangeIterator) HasNext() bool { return i.active }
func (i *pointRangeIterator) Next() CodePoint {
	if !i.active {
		panic(NewNoSuchElementException(nil, nil))
	}
	value := i.next
	i.active = value != i.p.Last
	if i.active {
		i.next += CodePoint(i.p.Stride)
	}
	return value
}

func (p *PointProgression) erasedIterator() Iterator[any] { return WidenIterator[any](p.Iterator()) }
