package rt

import (
	"iter"
	"strings"
	"unicode/utf16"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

func pointUnits(text any) []rune {
	switch v := text.(type) {
	case string:
		return text16.Units(v)
	case []rune:
		return v
	case *StringBuilder:
		return v.units
	case *strings.Builder:
		return text16.Units(v.String())
	default:
		panic(NewIllegalArgumentException(Ptr("Expected a CharSequence or CharArray"), nil))
	}
}

func pointBounds() { panic(NewIndexOutOfBoundsException(nil, nil)) }
func pointAt(units []rune, index, end int) CodePoint {
	if index < 0 || index >= end || end > len(units) {
		pointBounds()
	}
	a := units[index]
	if index+1 < end && IsSurrogatePair(a, units[index+1]) {
		return CodePoint(utf16.DecodeRune(a, units[index+1]))
	}
	return CodePoint(a)
}
func pointBefore(units []rune, index, start int) CodePoint {
	if start < 0 || index <= start || index > len(units) {
		pointBounds()
	}
	b := units[index-1]
	if index-2 >= start && IsSurrogatePair(units[index-2], b) {
		return CodePoint(utf16.DecodeRune(units[index-2], b))
	}
	return CodePoint(b)
}
func PointAt(text any, index int) CodePoint {
	units := pointUnits(text)
	return pointAt(units, index, len(units))
}
func ArrayPointAt(units []rune, index, end int) CodePoint { return pointAt(units, index, end) }
func PointBefore(text any, index, start int) CodePoint {
	return pointBefore(pointUnits(text), index, start)
}
func PointCount(text any, start, end int) int {
	units := pointUnits(text)
	if start < 0 || end > len(units) || start > end {
		pointBounds()
	}
	count := 0
	for start < end {
		start += pointAt(units, start, end).Size()
		count++
	}
	return count
}
func offsetPoints(units []rune, index, n, start, end int) int {
	if start < 0 || end > len(units) || start > index || index > end {
		pointBounds()
	}
	for n > 0 {
		index += pointAt(units, index, end).Size()
		n--
	}
	for n < 0 {
		index -= pointBefore(units, index, start).Size()
		n++
	}
	return index
}
func PointOffset(text any, index, n int) int {
	units := pointUnits(text)
	return offsetPoints(units, index, n, 0, len(units))
}
func ArrayPointOffset(units []rune, index, n, start, end int) int {
	return offsetPoints(units, index, n, start, end)
}

type PointIterator struct {
	text              []rune
	start, end, index int
}

func PointIteratorAt(text any, index int) *PointIterator {
	units := pointUnits(text)
	return NewPointIterator(units, index, 0, len(units))
}
func checkPointWindow(size, start, end int) {
	if start < 0 || end > size {
		pointBounds()
	}
	if start > end {
		panic(NewIllegalArgumentException(Ptr("startIndex exceeds endIndex"), nil))
	}
}
func NewPointIterator(units []rune, index, start, end int) *PointIterator {
	checkPointWindow(len(units), start, end)
	if index < start || index > end {
		pointBounds()
	}
	return &PointIterator{units, start, end, index}
}
func (i *PointIterator) HasNext() bool     { return i.index < i.end }
func (i *PointIterator) HasPrevious() bool { return i.index > i.start }
func (i *PointIterator) Next() CodePoint {
	if !i.HasNext() {
		panic(NewNoSuchElementException(nil, nil))
	}
	value := pointAt(i.text, i.index, i.end)
	i.index += value.Size()
	return value
}
func (i *PointIterator) Previous() CodePoint {
	if !i.HasPrevious() {
		panic(NewNoSuchElementException(nil, nil))
	}
	value := pointBefore(i.text, i.index, i.start)
	i.index -= value.Size()
	return value
}
func (i *PointIterator) NextIndex() int { return i.index }
func (i *PointIterator) PreviousIndex() int {
	if !i.HasPrevious() {
		return -1
	}
	return i.index - pointBefore(i.text, i.index, i.start).Size()
}
func (i *PointIterator) Advance(n int) { i.index = offsetPoints(i.text, i.index, n, i.start, i.end) }
func PointSequence(text any) iter.Seq[CodePoint] {
	return func(yield func(CodePoint) bool) {
		units := pointUnits(text)
		ArrayPointSequence(units, 0, len(units))(yield)
	}
}
func ArrayPointSequence(units []rune, start, end int) iter.Seq[CodePoint] {
	checkPointWindow(len(units), start, end)
	return func(yield func(CodePoint) bool) {
		for pos := start; pos < end; {
			value := pointAt(units, pos, end)
			if !yield(value) {
				return
			}
			pos += value.Size()
		}
	}
}

type pointBuilder interface {
	String() string
	Reset()
	WriteString(string) (int, error)
}

func BuilderPoint[B pointBuilder](b B, index int, value CodePoint, insert, remove bool) B {
	units := pointUnits(b)
	if index < 0 || index > len(units) {
		pointBounds()
	}
	end := index
	if !insert {
		end += pointAt(units, index, len(units)).Size()
	}
	buf := make([]rune, 0, len(units)+2)
	buf = append(buf, units[:index]...)
	if !remove {
		buf = append(buf, value.Chars()...)
	}
	buf = append(buf, units[end:]...)
	b.Reset()
	b.WriteString(text16.Text(buf))
	return b
}
func AppendPoint[B pointBuilder](b B, value CodePoint) B {
	b.WriteString(value.String())
	return b
}
