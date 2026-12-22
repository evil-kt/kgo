package strutil

import (
	"strings"

	"github.com/evil-kt/kgo/rt"
	"github.com/evil-kt/kgo/rt/internal/text16"
)

func Builder(capacity int) *strings.Builder {
	if capacity < 0 {
		badCount()
	}
	var b strings.Builder
	b.Grow(capacity)
	return &b
}
func Grow(b *strings.Builder, minCapacity int) {
	if minCapacity > b.Cap() {
		b.Grow(minCapacity - b.Len())
	}
}
func writeBuilder(b *strings.Builder, s string) *strings.Builder {
	b.Reset()
	b.WriteString(s)
	return b
}
func builderText(v any) string {
	switch x := v.(type) {
	case string:
		return x
	case []rune:
		return text16.Text(x)
	default:
		return rt.ToString(v)
	}
}
func Append(b *strings.Builder, value any, line bool) *strings.Builder {
	b.WriteString(builderText(value))
	if line {
		b.WriteByte('\n')
	}
	return b
}
func AppendRange(b *strings.Builder, v any, start, end int) *strings.Builder {
	b.WriteString(Substring(builderText(v), start, end))
	return b
}
func Insert(b *strings.Builder, index int, x any) *strings.Builder {
	return SetRange(b, index, index, builderText(x))
}
func InsertRange(b *strings.Builder, index int, x any, start, end int) *strings.Builder {
	return SetRange(b, index, index, Substring(builderText(x), start, end))
}
func SetRange(b *strings.Builder, start, end int, x string) *strings.Builder {
	src := b.String()
	n := text16.Length(src)
	return writeBuilder(b, ReplaceRange(src, start, min(n, end), x))
}
func DeleteAt(b *strings.Builder, index int) *strings.Builder {
	if index < 0 || index >= text16.Length(b.String()) {
		indexError()
	}
	return SetRange(b, index, index+1, "")
}
func SetAt(b *strings.Builder, index int, c rune) {
	x := text16.Units(b.String())
	if index < 0 || index >= len(x) {
		indexError()
	}
	x[index] = c
	writeBuilder(b, text16.Text(x))
}
func BuilderLength(b *strings.Builder, n int) {
	if n < 0 {
		indexError()
	}
	units := text16.Units(b.String())
	if n > len(units) {
		b.WriteString(strings.Repeat("\x00", n-len(units)))
	} else {
		writeBuilder(b, text16.Text(units[:n]))
	}
}
func ClearBuilder(b *strings.Builder) *strings.Builder   { b.Reset(); return b }
func TrimBuilder(b *strings.Builder)                     { writeBuilder(b, b.String()) }
func ReverseBuilder(b *strings.Builder) *strings.Builder { return writeBuilder(b, Reverse(b.String())) }
func BuilderText(b *strings.Builder) string {
	s := b.String()
	// A surrogate pair can be assembled one Char at a time.
	for i := 0; i+2 < len(s); i++ {
		if s[i] == 0xed && s[i+1]&0xe0 == 0xa0 {
			return text16.Text(text16.Units(s))
		}
	}
	return s
}
