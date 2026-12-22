package rt

import (
	"bufio"
	"encoding/base64"
	"fmt"
	"github.com/evil-kt/kgo/rt/internal/text16"
	"math"
	"os"
	"strings"
	"sync"
)

type PaddingOption int

const (
	PaddingOptionPresent PaddingOption = iota
	PaddingOptionAbsent
	PaddingOptionPresentOptional
	PaddingOptionAbsentOptional
)

func (p PaddingOption) String() string {
	return [...]string{"PRESENT", "ABSENT", "PRESENT_OPTIONAL", "ABSENT_OPTIONAL"}[p]
}

type Base64 struct {
	url     bool
	width   int
	padding PaddingOption
}

var Base64Default = &Base64{}
var Base64UrlSafe = &Base64{url: true}
var Base64Mime = &Base64{width: 76}
var Base64Pem = &Base64{width: 64}

func (b *Base64) Padding() PaddingOption { return b.padding }
func (b *Base64) LineLength() int        { return b.width }
func (b *Base64) EncodeSize(size int) int {
	if size < 0 || size > math.MaxInt32 {
		panic(NewIllegalArgumentException(Ptr("Input is too big"), nil))
	}
	out := int64(size/3) * 4
	if tail := size % 3; tail != 0 {
		if b.padding == PaddingOptionPresent || b.padding == PaddingOptionPresentOptional {
			out += 4
		} else {
			out += int64(tail + 1)
		}
	}
	if b.width > 0 && out > 0 {
		out += 2 * ((out - 1) / int64(b.width))
	}
	if out > math.MaxInt32 {
		panic(NewIllegalArgumentException(Ptr("Input is too big"), nil))
	}
	return int(out)
}
func checkEncodingSize(start, end int) {
	if end-start == 1 {
		msg := fmt.Sprintf("Input should have at least 2 symbols for Base64 decoding, startIndex: %d, endIndex: %d", start, end)
		panic(NewIllegalArgumentException(&msg, nil))
	}
}
func (b *Base64) DecodeSize(source []int8, start, end int) int {
	encodingBounds(len(source), start, end)
	checkEncodingSize(start, end)
	n := end - start
	if b.width == 0 {
		for count := 0; count < 2 && n > 0 && source[start+n-1] == '='; count++ {
			n--
		}
	} else {
		n = 0
		for _, v := range source[start:end] {
			if v == '=' {
				break
			}
			if v >= 'A' && v <= 'Z' || v >= 'a' && v <= 'z' || v >= '0' && v <= '9' || v == '+' || v == '/' {
				n++
			}
		}
	}
	return int(int64(n) * 3 / 4)
}
func (b *Base64) WithPadding(p PaddingOption) *Base64 {
	if b.padding == p {
		return b
	}
	copy := *b
	copy.padding = p
	return &copy
}
func (b *Base64) codec(pad bool) *base64.Encoding {
	codec := base64.StdEncoding
	if b.url {
		codec = base64.URLEncoding
	}
	if !pad {
		codec = codec.WithPadding(base64.NoPadding)
	}
	return codec
}
func encodingBounds(n, from, to int) {
	if from < 0 || to > n {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	if from > to {
		panic(NewIllegalArgumentException(Ptr("startIndex must not exceed endIndex"), nil))
	}
}
func encodeInto(src, dst []int8, index int) int {
	if index < 0 || index > len(dst)-len(src) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return copy(dst[index:], src)
}
func (b *Base64) Encode(a []int8, from, to int) string {
	encodingBounds(len(a), from, to)
	size := b.EncodeSize(to - from)
	padded := b.padding == PaddingOptionPresent || b.padding == PaddingOptionPresentOptional
	text := b.codec(padded).EncodeToString(Bytes(a[from:to]))
	if b.width <= 0 || len(text) <= b.width {
		return text
	}
	var buf strings.Builder
	buf.Grow(size)
	for len(text) > b.width {
		buf.WriteString(text[:b.width])
		buf.WriteString("\r\n")
		text = text[b.width:]
	}
	buf.WriteString(text)
	return buf.String()
}
func (b *Base64) EncodeBytes(a []int8, from, to int) []int8 {
	return Int8s([]byte(b.Encode(a, from, to)))
}
func (b *Base64) EncodeInto(a, dst []int8, offset, from, to int) int {
	return encodeInto(b.EncodeBytes(a, from, to), dst, offset)
}

// EncodeIntoAppendable preserves the caller's concrete destination type.
func EncodeIntoAppendable[A any](b *Base64, a []int8, dst A, start, end int) A {
	encoded := b.Encode(a, start, end)
	switch sink := any(dst).(type) {
	case Appendable:
		sink.KAppendText(encoded)
	case *strings.Builder:
		sink.WriteString(encoded)
	default:
		panic(NewClassCastException(Ptr("Expected Appendable"), nil))
	}
	return dst
}

func (b *Base64) Append(a []int8, dst *strings.Builder, from, to int) *strings.Builder {
	dst.WriteString(b.Encode(a, from, to))
	return dst
}
func (b *Base64) DecodeText(s string, from, to int) []int8 {
	u := text16.Units(s)
	encodingBounds(len(u), from, to)
	checkEncodingSize(from, to)
	return b.decode(text16.Text(u[from:to]))
}
func (b *Base64) DecodeBytes(a []int8, from, to int) []int8 {
	encodingBounds(len(a), from, to)
	checkEncodingSize(from, to)
	return b.decode(string(Bytes(a[from:to])))
}
func (b *Base64) DecodeIntoText(s string, dst []int8, n, from, to int) int {
	return encodeInto(b.DecodeText(s, from, to), dst, n)
}
func (b *Base64) DecodeIntoBytes(a, dst []int8, n, from, to int) int {
	return encodeInto(b.DecodeBytes(a, from, to), dst, n)
}
func (b *Base64) decode(s string) []int8 {
	if b.width != 0 {
		s = strings.Map(func(r rune) rune {
			if r == '+' || r == '/' || r == '=' || r >= '0' && r <= '9' || r >= 'A' && r <= 'Z' || r >= 'a' && r <= 'z' {
				return r
			}
			return -1
		}, s)
	} else if strings.ContainsAny(s, "\r\n") {
		panic(NewIllegalArgumentException(Ptr("Unexpected line break in Base64"), nil))
	}
	invalid := func(reason string) { panic(NewIllegalArgumentException(Ptr(reason), nil)) }
	data, tail, hasPad := strings.Cut(s, "=")
	remainder := len(data) % 4
	if remainder == 1 {
		invalid("The last unit of input does not have enough bits")
	}
	if hasPad {
		if remainder == 0 {
			invalid(fmt.Sprintf("Redundant pad character at index %d", len(data)))
		}
		if b.padding == PaddingOptionAbsent {
			invalid("The padding option is set to ABSENT, but the input has a pad character")
		}
		if remainder == 2 {
			if !strings.HasPrefix(tail, "=") {
				invalid("Missing one pad character")
			}
			tail = tail[1:]
		}
		if tail != "" {
			invalid("Symbol is prohibited after the pad character")
		}
	} else if remainder != 0 && b.padding == PaddingOptionPresent {
		invalid("The padding option is set to PRESENT, but the input is not properly padded")
	}
	codec := b.codec(hasPad)
	out, err := codec.Strict().DecodeString(s)
	if err != nil {
		if _, nonStrict := codec.DecodeString(s); nonStrict == nil {
			invalid("The pad bits must be zeros")
		}
		invalid(err.Error())
	}
	return Int8s(out)
}

var stdin = struct {
	sync.Mutex
	reader *bufio.Reader
}{reader: bufio.NewReader(os.Stdin)}

func ReadlnOrNull() *string {
	stdin.Lock()
	defer stdin.Unlock()
	text, err := stdin.reader.ReadString('\n')
	if err != nil && len(text) == 0 {
		return nil
	}
	if strings.HasSuffix(text, "\n") {
		text = strings.TrimSuffix(strings.TrimSuffix(text, "\n"), "\r")
	}
	return &text
}
func Readln() string {
	if text := ReadlnOrNull(); text != nil {
		return *text
	}
	panic(NewRuntimeException(Ptr("EOF has already been reached"), nil))
}
