package strutil

import (
	"github.com/evil-kt/kgo/rt"
	"math"
	"strconv"
	"strings"
)

func asciiDigits(s string, base int) string {
	checkRadix(base)
	var b strings.Builder
	for i, r := range s {
		if r < 128 {
			if b.Len() > 0 {
				b.WriteByte(byte(r))
			}
			continue
		}
		if b.Len() == 0 {
			b.WriteString(s[:i])
		}
		d := Digit(r, base, false)
		if d == nil {
			return ""
		}
		b.WriteRune(DigitChar(*d, base))
	}
	if b.Len() > 0 {
		return b.String()
	}
	return s
}
func ParseInt[T ~int | ~int8 | ~int16 | ~int64](s string, radix, width int, strict bool) *T {
	v, err := strconv.ParseInt(asciiDigits(s, radix), radix, width)
	if err != nil {
		if strict {
			panic(numberFormatError(s))
		}
		return nil
	}
	result := T(v)
	return &result
}
func ParseUint[T ~uint | ~uint8 | ~uint16 | ~uint64](s string, radix, width int, strict bool) *T {
	v, err := strconv.ParseUint(strings.TrimPrefix(asciiDigits(s, radix), "+"), radix, width)
	if err != nil {
		if strict {
			panic(rt.NewNumberFormatException(rt.Ptr("Invalid number format: '"+s+"'"), nil))
		}
		return nil
	}
	result := T(v)
	return &result
}
func checkedFloat(s string, bits int, strict bool) *float64 {
	// JVM floating-point syntax trims only U+0000 through U+0020.
	value := strings.TrimFunc(s, func(r rune) bool { return r <= 0x20 })
	switch value {
	case "+Infinity", "Infinity":
		return rt.Ptr(math.Inf(1))
	case "-Infinity":
		return rt.Ptr(math.Inf(-1))
	case "-NaN", "+NaN", "NaN":
		return rt.Ptr(math.Float64frombits(0x7ff8000000000000))
	}
	if len(value) > 0 && strings.ContainsRune("dDfF", rune(value[len(value)-1])) {
		value = value[:len(value)-1]
	}
	x, err := strconv.ParseFloat(value, bits)
	if strings.Contains(value, "_") || math.IsNaN(x) || (math.IsInf(x, 0) && err == nil) || (err != nil && !math.IsInf(x, 0)) {
		if strict {
			panic(numberFormatError(s))
		}
		return nil
	}
	return &x
}
func ReadDouble(s string, strict bool) *float64 { return checkedFloat(s, 64, strict) }
func ReadFloat(s string, strict bool) *float32 {
	if x := checkedFloat(s, 32, strict); x != nil {
		return rt.Ptr(float32(*x))
	}
	return nil
}
func ReadBoolean(s string, strict bool) *bool {
	if s == "true" {
		return rt.Ptr(true)
	}
	if s == "false" {
		return rt.Ptr(false)
	}
	if strict {
		panic(rt.NewIllegalArgumentException(rt.Ptr("The string doesn't represent a boolean value: "+s), nil))
	}
	return nil
}
func BoolOrFalse(v any) bool { s := optionalText(v); return s != nil && strings.EqualFold(*s, "true") }
func UnsignedRadix(x uint64, radix int) string {
	checkRadix(radix)
	return strconv.FormatUint(x, radix)
}
