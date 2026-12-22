package rt

import (
	"math"
	"slices"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

// StringBuilder indexes Kotlin Char values, including isolated surrogates.
// Capacity is measured in UTF-16 code units, independently of Go's byte
// buffer growth and allocation rounding.
type StringBuilder struct{ units []rune }

func NewStringBuilder(capacity int) *StringBuilder {
	return &StringBuilder{units: make([]rune, 0, ArraySize(capacity))}
}

func StringBuilderFrom(s CharSequence) *StringBuilder {
	n := CharLength(s)
	checkBuilderLength(16, n)
	return NewStringBuilder(n+16).AppendRange(s, 0, n)
}

func checkBuilderLength(length, delta int) int {
	if delta < 0 || delta > math.MaxInt32-length {
		panic(NewError(Ptr("Required string length exceeds the supported range"), nil))
	}
	return length + delta
}

func (b *StringBuilder) Len() int     { return len(b.units) }
func (b *StringBuilder) KLength() int { return b.Len() }
func (b *StringBuilder) Cap() int     { return cap(b.units) }

// Compare the stored UTF-16 units, including isolated surrogates.
func (b *StringBuilder) CompareTo(other *StringBuilder) int {
	return slices.Compare(b.units, other.units)
}
func (b *StringBuilder) String() string        { return text16.Text(b.units) }
func (b *StringBuilder) Reset()                { b.units = b.units[:0] }
func (b *StringBuilder) Clear() *StringBuilder { b.Reset(); return b }

func (b *StringBuilder) EnsureCapacity(size int) {
	if size <= b.Cap() {
		return
	}
	checkBuilderLength(0, size)
	capacity := max(size, min(math.MaxInt32, 2*b.Cap()+2))
	fresh := make([]rune, b.Len(), capacity)
	copy(fresh, b.units)
	b.units = fresh
}
func (b *StringBuilder) TrimToSize() {
	if b.Len() == b.Cap() {
		return
	}
	fresh := make([]rune, b.Len())
	copy(fresh, b.units)
	b.units = fresh
}
func (b *StringBuilder) SetLength(n int) {
	if n < 0 {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	b.EnsureCapacity(n)
	old := b.Len()
	b.units = b.units[:n]
	if n > old {
		clear(b.units[old:])
	}
}
func (b *StringBuilder) KCharAt(index int) rune {
	if index < 0 || index >= b.Len() {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return b.units[index]
}
func (b *StringBuilder) SetAt(index int, value rune) {
	if index < 0 || index >= b.Len() {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	b.units[index] = value
}

func checkBuilderSlice(start, end, size int) {
	if start < 0 || start > end || end > size {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
}

func (b *StringBuilder) KSubSequence(start, end int) CharSequence {
	checkBuilderSlice(start, end, b.Len())
	return text16.Text(b.units[start:end])
}

// Source ranges are snapshotted before shifting the destination. The
// source can be this builder or a user view reading from the same object.
func (b *StringBuilder) replace(start, end int, units []rune) *StringBuilder {
	checkBuilderSlice(start, end, b.Len())
	n := checkBuilderLength(b.Len()-(end-start), len(units))
	b.EnsureCapacity(n)
	old := b.Len()
	if n > old {
		b.units = b.units[:n]
	}
	copy(b.units[start+len(units):], b.units[end:old])
	copy(b.units[start:], units)
	b.units = b.units[:n]
	return b
}

func (b *StringBuilder) SetRange(start, end int, value string) *StringBuilder {
	return b.replace(start, min(end, b.Len()), text16.Units(value))
}
func (b *StringBuilder) DeleteAt(index int) *StringBuilder {
	return b.replace(index, index+1, nil)
}
func (b *StringBuilder) Reverse() *StringBuilder {
	slices.Reverse(b.units)
	for i := 1; i < b.Len(); i++ {
		if IsSurrogatePair(b.units[i], b.units[i-1]) {
			b.units[i-1], b.units[i] = b.units[i], b.units[i-1]
			i++
		}
	}
	return b
}

func (b *StringBuilder) appendUnits(units []rune) *StringBuilder {
	b.EnsureCapacity(checkBuilderLength(b.Len(), len(units)))
	b.units = append(b.units, units...)
	return b
}

func (b *StringBuilder) WriteString(s string) (int, error) {
	b.appendUnits(text16.Units(s))
	return len(s), nil
}

func (b *StringBuilder) addLine(line bool) *StringBuilder {
	if line {
		b.KAppendChar('\n')
	}
	return b
}
func (b *StringBuilder) Append(value any, line bool) *StringBuilder {
	switch v := value.(type) {
	case rune:
		b.KAppendChar(v)
	case []rune:
		b.appendUnits(v)
	default:
		b.WriteString(ToString(value))
	}
	return b.addLine(line)
}

func (b *StringBuilder) AppendSequence(value CharSequence, line bool) *StringBuilder {
	if isNilValue(value) {
		value = "null"
	}
	return b.AppendRange(value, 0, CharLength(value)).addLine(line)
}
func (b *StringBuilder) KAppendChar(value rune) Appendable {
	b.EnsureCapacity(checkBuilderLength(b.Len(), 1))
	b.units = append(b.units, value)
	return b
}
func (b *StringBuilder) KAppendText(value CharSequence) Appendable {
	return b.AppendSequence(value, false)
}
func (b *StringBuilder) KAppendRange(value CharSequence, start, end int) Appendable {
	return b.AppendRange(value, start, end)
}

func (b *StringBuilder) Insert(index int, value any) *StringBuilder {
	if chars, ok := value.([]rune); ok {
		return b.replace(index, index, chars)
	}
	return b.replace(index, index, text16.Units(ToString(value)))
}
func (b *StringBuilder) InsertSequence(index int, value CharSequence) *StringBuilder {
	checkBuilderSlice(index, index, b.Len())
	if isNilValue(value) {
		value = "null"
	}
	return b.InsertRange(index, value, 0, CharLength(value))
}
func (b *StringBuilder) AppendRange(value any, start, end int) *StringBuilder {
	return b.InsertRange(b.Len(), value, start, end)
}
func (b *StringBuilder) InsertRange(index int, value any, start, end int) *StringBuilder {
	checkBuilderSlice(index, index, b.Len())
	if isNilValue(value) {
		value = "null"
	}
	if chars, ok := value.([]rune); ok {
		checkBuilderSlice(start, end, len(chars))
		return b.replace(index, index, chars[start:end])
	}

	// Check size before allocation and before invoking any user-supplied get.
	checkBuilderSlice(start, end, CharLength(value))
	checkBuilderLength(b.Len(), end-start)
	var units []rune
	switch x := value.(type) {
	case *StringBuilder:
		units = x.units[start:end]
		if x == b && index != b.Len() {
			units = slices.Clone(units)
		}
	case charSource:
		units = make([]rune, end-start)
		for i := range units {
			units[i] = x.KCharAt(i + start)
		}
	default:
		units = text16.Units(SequenceText(value))[start:end]
	}
	if index == b.Len() {
		return b.appendUnits(units)
	}
	return b.replace(index, index, units)
}
