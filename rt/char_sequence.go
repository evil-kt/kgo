package rt

import (
	"iter"
	"strings"
	"unicode/utf8"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

// Strings keep their Go representation. The other carriers are builder
// pointers and objects implementing the Kotlin CharSequence members below.
// Read the contents at the operation that needs them, never on assignment.
type CharSequence = any

type charSource interface {
	KLength() int
	KCharAt(int) rune
	KSubSequence(int, int) CharSequence
}

func IsCharSequence(source any) bool {
	if isNilValue(source) {
		return false
	}
	switch source.(type) {
	case string, *string, *strings.Builder, charSource:
		return true
	}
	return false
}

func SequenceText(source CharSequence) string {
	switch v := source.(type) {
	case string:
		return v
	case *string:
		if v != nil {
			return *v
		}
	case *StringBuilder:
		if v != nil {
			return v.String()
		}
	case *strings.Builder:
		if v != nil {
			text := v.String()
			if !utf8.ValidString(text) {
				return text16.Text(text16.Units(text))
			}
			return text
		}
	case charSource:
		chars := make([]rune, v.KLength())
		for i := range chars {
			chars[i] = v.KCharAt(i)
		}
		return text16.Text(chars)
	}
	if isNilValue(source) {
		panic(NewNullPointerException(nil, nil))
	}
	panic(NewClassCastException(Ptr("Expected CharSequence"), nil))
}
func NullableSequenceText(source CharSequence) *string {
	if isNilValue(source) {
		return nil
	}
	return Ptr(SequenceText(source))
}
func CharLength(source CharSequence) int {
	if x, ok := source.(charSource); ok {
		return x.KLength()
	}
	return text16.Length(SequenceText(source))
}
func CharAt(source CharSequence, index int) rune {
	if x, ok := source.(charSource); ok {
		return x.KCharAt(index)
	}
	value, ok := text16.At(SequenceText(source), index)
	if !ok {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return value
}
func CharSubSequence(source CharSequence, start, end int) CharSequence {
	if x, ok := source.(charSource); ok {
		return x.KSubSequence(start, end)
	}
	values := text16.Units(SequenceText(source))
	if start < 0 || start > end || end > len(values) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return text16.Text(values[start:end])
}
func CharUnits(source CharSequence) iter.Seq2[int, rune] {
	return func(yield func(int, rune) bool) {
		if s, ok := source.(string); ok {
			for i, v := range text16.Units(s) {
				if !yield(i, v) {
					return
				}
			}
			return
		}
		if b, ok := source.(*strings.Builder); ok {
			var text string
			var units []rune
			for i := 0; ; i++ {
				if value := b.String(); value != text {
					text = value
					units = text16.Units(text)
				}
				if i >= len(units) || !yield(i, units[i]) {
					return
				}
			}
		}
		for i := 0; i < CharLength(source); i++ {
			if !yield(i, CharAt(source, i)) {
				return
			}
		}
	}
}

func CharSequenceType(value any, nullable bool) bool {
	if isNilValue(value) {
		return nullable
	}
	return IsCharSequence(value)
}
func AsCharSequence(value any, nullable, safe bool) CharSequence {
	if isNilValue(value) && nullable {
		return nil
	}
	if IsCharSequence(value) {
		return unbox(value)
	}
	if safe {
		return nil
	}
	panic(NewClassCastException(Ptr("Expected CharSequence"), nil))
}
