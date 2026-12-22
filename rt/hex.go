package rt

import (
	"fmt"
	"math"
	"strconv"
	"strings"
)

type HexFormat struct {
	UpperCase bool
	Bytes     *BytesHexFormat
	Number    *NumberHexFormat
}
type BytesHexFormat struct {
	BytesPerLine, BytesPerGroup                           int
	GroupSeparator, ByteSeparator, BytePrefix, ByteSuffix string
}
type NumberHexFormat struct {
	Prefix, Suffix     string
	RemoveLeadingZeros bool
	MinLength          int
}

func NewHexFormat(upper bool) *HexFormat {
	return &HexFormat{upper, &BytesHexFormat{BytesPerLine: math.MaxInt32, BytesPerGroup: math.MaxInt32, GroupSeparator: "  "}, &NumberHexFormat{MinLength: 1}}
}

var HexDefault = NewHexFormat(false)
var HexUpperCase = &HexFormat{UpperCase: true, Bytes: HexDefault.Bytes, Number: HexDefault.Number}

func NewHexBuilder() *HexFormat { return &HexFormat{} }
func (h *HexFormat) BytesBuilder() *BytesHexFormat {
	if h.Bytes == nil {
		value := *HexDefault.Bytes
		h.Bytes = &value
	}
	return h.Bytes
}
func (h *HexFormat) NumberBuilder() *NumberHexFormat {
	if h.Number == nil {
		value := *HexDefault.Number
		h.Number = &value
	}
	return h.Number
}
func (h *HexFormat) Freeze() *HexFormat {
	out := &HexFormat{UpperCase: h.UpperCase, Bytes: HexDefault.Bytes, Number: HexDefault.Number}
	if h.Bytes != nil {
		value := *h.Bytes
		out.Bytes = &value
	}
	if h.Number != nil {
		value := *h.Number
		out.Number = &value
	}
	return out
}
func (h *HexFormat) SetUpperCase(v bool)                { h.UpperCase = v }
func (h *NumberHexFormat) SetRemoveLeadingZeros(v bool) { h.RemoveLeadingZeros = v }

func positiveOption(name string, value int) int {
	if value <= 0 {
		panic(NewIllegalArgumentException(Ptr(fmt.Sprintf("Non-positive values are prohibited for %s, but was %d", name, value)), nil))
	}
	return value
}
func textOption(name, value string) string {
	if strings.ContainsAny(value, "\r\n") {
		panic(NewIllegalArgumentException(Ptr("LF and CR characters are prohibited in "+name+", but was "+value), nil))
	}
	return value
}
func (h *NumberHexFormat) SetPrefix(v string)   { h.Prefix = textOption("prefix", v) }
func (h *NumberHexFormat) SetSuffix(v string)   { h.Suffix = textOption("suffix", v) }
func (h *NumberHexFormat) SetMinLength(v int)   { h.MinLength = positiveOption("minLength", v) }
func (h *BytesHexFormat) SetBytesPerLine(v int) { h.BytesPerLine = positiveOption("bytesPerLine", v) }
func (h *BytesHexFormat) SetBytesPerGroup(v int) {
	h.BytesPerGroup = positiveOption("bytesPerGroup", v)
}
func (h *BytesHexFormat) SetGroupSeparator(v string) {
	h.GroupSeparator = v
}
func (h *BytesHexFormat) SetByteSeparator(v string) { h.ByteSeparator = textOption("byteSeparator", v) }
func (h *BytesHexFormat) SetBytePrefix(v string)    { h.BytePrefix = textOption("bytePrefix", v) }
func (h *BytesHexFormat) SetByteSuffix(v string)    { h.ByteSuffix = textOption("byteSuffix", v) }
func (h *BytesHexFormat) String() string {
	return fmt.Sprintf("BytesHexFormat(\n    bytesPerLine = %d,\n    bytesPerGroup = %d,\n    groupSeparator = \"%s\",\n    byteSeparator = \"%s\",\n    bytePrefix = \"%s\",\n    byteSuffix = \"%s\"\n)", h.BytesPerLine, h.BytesPerGroup, h.GroupSeparator, h.ByteSeparator, h.BytePrefix, h.ByteSuffix)
}
func (h *NumberHexFormat) String() string {
	return fmt.Sprintf("NumberHexFormat(\n    prefix = \"%s\",\n    suffix = \"%s\",\n    removeLeadingZeros = %t,\n    minLength = %d\n)", h.Prefix, h.Suffix, h.RemoveLeadingZeros, h.MinLength)
}
func (h *HexFormat) String() string {
	indent := func(s string) string { return strings.ReplaceAll(s, "\n", "\n    ") }
	return fmt.Sprintf("HexFormat(\n    upperCase = %t,\n    bytes = %s,\n    number = %s\n)", h.UpperCase, indent(h.Bytes.String()), indent(h.Number.String()))
}

type hexWord interface {
	int8 | int16 | int | int64 | uint8 | uint16 | uint | uint64
}

func FormatHexWord[T hexWord](v T, width int, format *HexFormat) string {
	n := format.Number
	value := uint64(v) & (uint64(1)<<width - 1)
	digits := strconv.FormatUint(value, 16)
	if format.UpperCase {
		digits = strings.ToUpper(digits)
	}
	length := n.MinLength
	if !n.RemoveLeadingZeros {
		length = max(length, width/4)
	}
	if len(digits) < length {
		digits = strings.Repeat("0", length-len(digits)) + digits
	}
	return n.Prefix + digits + n.Suffix
}
func (b *BytesHexFormat) separator(i int) string {
	if i == 0 {
		return ""
	}
	column := i % b.BytesPerLine
	if column == 0 {
		return "\n"
	}
	if column%b.BytesPerGroup == 0 {
		return b.GroupSeparator
	}
	return b.ByteSeparator
}
func FormatHexBytes[T int8 | byte](values []T, start, end int, format *HexFormat) string {
	if start < 0 || end > len(values) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	if start > end {
		panic(NewIllegalArgumentException(nil, nil))
	}
	b := format.Bytes
	digits := "0123456789abcdef"
	if format.UpperCase {
		digits = "0123456789ABCDEF"
	}
	var out strings.Builder
	expected := b.sizing().size(end - start)
	if expected > math.MaxInt32 {
		panic(NewIllegalArgumentException(Ptr("Result is too large"), nil))
	}
	out.Grow(int(expected))
	for i, x := range values[start:end] {
		v := byte(x)
		out.WriteString(b.separator(i))
		out.WriteString(b.BytePrefix)
		out.WriteByte(digits[v>>4])
		out.WriteByte(digits[v&15])
		out.WriteString(b.ByteSuffix)
	}
	return out.String()
}
func badHex(reason string) { panic(NewNumberFormatException(Ptr(reason), nil)) }
func nibble(d byte) byte {
	switch {
	case d >= '0' && d <= '9':
		return d - '0'
	case d >= 'a' && d <= 'f':
		return d - 'a' + 10
	case d >= 'A' && d <= 'F':
		return d - 'A' + 10
	}
	badHex("Expected hexadecimal digit, got " + string(d))
	return 0
}
func ParseHexWord(s string, width int, format *HexFormat) uint64 {
	n := format.Number
	start, end := len(n.Prefix), len(s)-len(n.Suffix)
	if end <= start || !strings.EqualFold(s[:start], n.Prefix) || !strings.EqualFold(s[end:], n.Suffix) {
		badHex("Invalid hexadecimal number: " + s)
	}
	var result uint64
	for i := start; i < end; i++ {
		v := nibble(s[i])
		if end-i > width/4 && v != 0 {
			badHex("Too many hexadecimal digits for target type")
		}
		result = result<<4 | uint64(v)
	}
	return result
}
func ParseHexBytes(s string, format *HexFormat) []int8 {
	b := format.Bytes
	pos := 0
	eat := func(token string) {
		if token == "\n" && pos < len(s) && s[pos] == '\r' {
			pos++
			if pos < len(s) && s[pos] == '\n' {
				pos++
			}
			return
		}
		end := pos + len(token)
		if end > len(s) || !strings.EqualFold(s[pos:end], token) {
			badHex("Expected " + token + " at index " + strconv.Itoa(pos))
		}
		pos = end
	}
	out := make([]int8, 0, b.sizing().maxBytes(len(s)))
	for pos < len(s) {
		eat(b.separator(len(out)))
		eat(b.BytePrefix)
		if pos+2 > len(s) {
			badHex("Expected two hexadecimal digits at index " + strconv.Itoa(pos))
		}
		out = append(out, int8(nibble(s[pos])<<4|nibble(s[pos+1])))
		pos += 2
		eat(b.ByteSuffix)
	}
	return out
}
