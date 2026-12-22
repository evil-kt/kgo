package rt

import (
	"github.com/evil-kt/kgo/rt/internal/text16"
	"strings"
)

// Appendable overloads have distinct backend names so Kotlin implementations
// can keep covariant return types for their public append methods.
type Appendable interface {
	KAppendChar(rune) Appendable
	KAppendText(CharSequence) Appendable
	KAppendRange(CharSequence, int, int) Appendable
}
type builderSink struct{ builder *strings.Builder }

func BuilderSink(b *strings.Builder) Appendable {
	if b == nil {
		return nil
	}
	return builderSink{b}
}
func (s builderSink) String() string { return text16.Text(text16.Units(s.builder.String())) }
func (s builderSink) KAppendChar(c rune) Appendable {
	s.builder.WriteString(text16.Char(c))
	return s
}
func (s builderSink) KAppendText(text CharSequence) Appendable {
	if isNilValue(text) {
		s.builder.WriteString("null")
	} else {
		s.builder.WriteString(SequenceText(text))
	}
	return s
}
func (s builderSink) KAppendRange(text CharSequence, start, end int) Appendable {
	value := "null"
	if !isNilValue(text) {
		value = SequenceText(text)
	}
	units := text16.Units(value)
	if start < 0 || end > len(units) || start > end {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	s.builder.WriteString(text16.Text(units[start:end]))
	return s
}
