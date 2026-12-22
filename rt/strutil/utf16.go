package strutil

import (
	"strings"
	"unicode"
	"unicode/utf8"

	"github.com/evil-kt/kgo/rt"
	"github.com/evil-kt/kgo/rt/internal/text16"
)

func indexError() { panic(rt.NewIndexOutOfBoundsException(nil, nil)) }
func checkBounds(n, first, last int) {
	if first < 0 || first > last || last > n {
		indexError()
	}
}
func Substring(s string, first, last int) string {
	x := text16.Units(s)
	checkBounds(len(x), first, last)
	return text16.Text(x[first:last])
}
func Suffix(s string, first int) string { return Substring(s, first, text16.Length(s)) }

// Slice-like conversions check the outer bounds first. A reversed
// interval inside those bounds is a separate Kotlin argument error.
func checkConversionRange(n, first, last int) {
	if first < 0 || last > n {
		indexError()
	}
	if first > last {
		panic(rt.NewIllegalArgumentException(rt.Ptr("startIndex exceeds endIndex"), nil))
	}
}
func Subsequence(s string, first, last int) []rune {
	x := text16.Units(s)
	checkConversionRange(len(x), first, last)
	return x[first:last]
}

func TextSize(s string) int { return text16.Length(s) }
func UnitAt(s string, n int) rune {
	v, ok := text16.At(s, n)
	if !ok {
		indexError()
	}
	return v
}
func AtOrNil(s string, n int) *rune {
	v, ok := text16.At(s, n)
	if !ok {
		return nil
	}
	return &v
}
func UnitString(ch rune) string { return text16.Char(ch) }
func StringFromChars(a []rune, offset, count int) string {
	if offset < 0 || count < 0 || count > len(a)-offset {
		indexError()
	}
	return text16.Text(a[offset : offset+count])
}
func JoinChars(a []rune, start, end int) string {
	checkConversionRange(len(a), start, end)
	return text16.Text(a[start:end])
}
func Reverse(s string) string { return text16.Reverse(s) }

func badCount() {
	panic(rt.NewIllegalArgumentException(rt.Ptr("Requested character count is less than zero."), nil))
}
func TakeDrop(s string, n int, last, drop bool) string {
	if n < 0 {
		panic(rt.NewIllegalArgumentException(rt.Ptr("Requested character count "+rt.ToString(n)+" is less than zero."), nil))
	}
	x := text16.Units(s)
	n = min(n, len(x))
	if last {
		n = len(x) - n
	}
	if last != drop {
		return text16.Text(x[n:])
	}
	return text16.Text(x[:n])
}
func Repeat(s string, n int) string {
	if n < 0 {
		badCount()
	}
	return strings.Repeat(s, n)
}
func Pad(s string, n int, c rune, start bool) string {
	if n < 0 {
		badCount()
	}
	if d := n - text16.Length(s); d > 0 {
		pad := strings.Repeat(text16.Char(c), d)
		if start {
			return pad + s
		}
		return s + pad
	}
	return s
}

func Find(s, part string, start int, ignore, back bool) int {
	return text16.Index(text16.Units(s), text16.Units(part), start, ignore, back)
}
func FindChar(s string, c rune, start int, ignore, back bool) int {
	return text16.Index(text16.Units(s), []rune{c}, start, ignore, back)
}
func MatchAt(s, part string, start int, ignore bool) bool {
	return text16.AtMatch(text16.Units(s), start, text16.Units(part), ignore)
}
func Ends(s, part string, ignore bool) bool {
	return MatchAt(s, part, text16.Length(s)-text16.Length(part), ignore)
}
func EqualChars(a, b rune, ignore bool) bool { return text16.Equal(a, b, ignore) }
func optionalText(v any) *string {
	switch x := v.(type) {
	case string:
		return &x
	case *string:
		return x
	case nil:
		return nil
	default:
		return rt.Ptr(rt.ToString(v))
	}
}
func TextEquals(a, b any, ignore bool) bool {
	x, y := optionalText(a), optionalText(b)
	if x == nil || y == nil {
		return x == y
	}
	return TextCompare(*x, *y, ignore) == 0
}
func TextCompare(a, b string, ignore bool) int {
	if !ignore {
		return text16.Compare(a, b)
	}
	x, y := text16.Units(a), text16.Units(b)
	for i := 0; i < len(x) && i < len(y); i++ {
		if x[i] == y[i] {
			continue
		}
		l, r := unicode.ToLower(unicode.ToUpper(x[i])), unicode.ToLower(unicode.ToUpper(y[i]))
		if l != r {
			return int(l - r)
		}
	}
	return len(x) - len(y)
}
func RegionMatches(a string, i int, b string, j, n int, ignore bool) bool {
	x, y := text16.Units(a), text16.Units(b)
	if i < 0 || j < 0 || i > len(x)-n || j > len(y)-n {
		return false
	}
	if n <= 0 {
		return true
	}
	return text16.AtMatch(x, i, y[j:j+n], ignore)
}
func Replace(s, old, replacement string, ignore, first bool) string {
	x, needle := text16.Units(s), text16.Units(old)
	var b strings.Builder
	last := 0
	for i := 0; i <= len(x); {
		if !text16.AtMatch(x, i, needle, ignore) {
			i++
			continue
		}
		b.WriteString(text16.Text(x[last:i]))
		b.WriteString(replacement)
		last = i + len(needle)
		if first {
			break
		}
		i += max(1, len(needle))
	}
	b.WriteString(text16.Text(x[last:]))
	return b.String()
}
func ReplaceRange(s string, i, j int, value string) string {
	x := text16.Units(s)
	checkBounds(len(x), i, j)
	return text16.Text(x[:i]) + value + text16.Text(x[j:])
}

func SplitText(s string, delimiters []string, ignore bool, limit int) []string {
	if limit < 0 {
		badCount()
	}
	if len(delimiters) == 0 || limit == 1 {
		return []string{s}
	}
	x := text16.Units(s)
	all := make([][]rune, len(delimiters))
	for i, d := range delimiters {
		all[i] = text16.Units(d)
	}
	pieces := make([]string, 0, 4)
	last := 0
	for i := 0; i <= len(x) && (limit == 0 || len(pieces) < limit-1); {
		step := 1
		for _, d := range all {
			if text16.AtMatch(x, i, d, ignore) {
				pieces = append(pieces, text16.Text(x[last:i]))
				last = i + len(d)
				step = max(step, len(d))
				break
			}
		}
		i += step
	}
	return append(pieces, text16.Text(x[last:]))
}
func SplitChars(s string, delimiters []rune, ignore bool, limit int) []string {
	all := make([]string, len(delimiters))
	for i, c := range delimiters {
		all[i] = text16.Char(c)
	}
	return SplitText(s, all, ignore, limit)
}
func IndexOfAny(s string, chars []rune, start int, ignore, back bool) int {
	x := text16.Units(s)
	i, step := max(start, 0), 1
	if back {
		i, step = min(len(x)-1, start), -1
	}
	for ; i >= 0 && i < len(x); i += step {
		for _, c := range chars {
			if text16.Equal(c, x[i], ignore) {
				return i
			}
		}
	}
	return -1
}
func FindAny(s string, parts []string, start int, ignore, back bool) *rt.Pair[int, string] {
	x := text16.Units(s)
	i, step := max(start, 0), 1
	if back {
		i, step = min(len(x)-1, start), -1
	}
	for ; i >= 0 && i <= len(x); i += step {
		for _, p := range parts {
			if text16.AtMatch(x, i, text16.Units(p), ignore) {
				return &rt.Pair[int, string]{First: i, Second: p}
			}
		}
	}
	return nil
}
func CharsInto(s string, dst []rune, offset, from, to int) []rune {
	part := Subsequence(s, from, to)
	checkBounds(len(dst), offset, offset+len(part))
	copy(dst[offset:], part)
	return dst
}
func UTF8Bytes(s string, strict bool) []int8 {
	encoded, valid := text16.Encode(s)
	if strict && !valid {
		panic(rt.NewCharacterCodingException(rt.Ptr("Malformed input"), nil))
	}
	return rt.Int8s([]byte(encoded))
}
func checkEncodingSlice(length, from, to int) {
	if from < 0 || to > length {
		indexError()
	}
	if from > to {
		panic(rt.NewIllegalArgumentException(rt.Ptr("startIndex must not exceed endIndex"), nil))
	}
}
func UTF8Slice(s string, i, j int, strict bool) []int8 {
	units := text16.Units(s)
	checkEncodingSlice(len(units), i, j)
	return UTF8Bytes(text16.Text(units[i:j]), strict)
}
func UTF8Text(bytes []int8, strict bool) string {
	s := string(rt.Bytes(bytes))
	if utf8.ValidString(s) {
		return s
	}
	if strict {
		panic(rt.NewCharacterCodingException(rt.Ptr("Malformed input"), nil))
	}
	// Replace a malformed prefix once. A valid following starter remains
	// available to the next iteration. Overlong and out-of-range encodings
	// reject the very first continuation, while an encoded surrogate is
	// one invalid three-byte unit on the JVM.
	var out strings.Builder
	out.Grow(len(s))
	for len(s) > 0 {
		ch, n := utf8.DecodeRuneInString(s)
		if ch == utf8.RuneError && n == 1 {
			n = malformedPrefix(s)
		}
		out.WriteRune(ch)
		s = s[n:]
	}
	return out.String()
}
func malformedPrefix(s string) int {
	lead := s[0]
	if lead < 0xe0 || lead > 0xf4 || len(s) < 2 {
		return 1
	}
	next := s[1]
	if next&0xc0 != 0x80 || lead == 0xe0 && next < 0xa0 || lead == 0xf0 && next < 0x90 || lead == 0xf4 && next > 0x8f {
		return 1
	}
	if len(s) < 3 || s[2]&0xc0 != 0x80 {
		return 2
	}
	return 3
}
func DecodeSlice(bytes []int8, i, j int, strict bool) string {
	checkEncodingSlice(len(bytes), i, j)
	return UTF8Text(bytes[i:j], strict)
}
