package rt

import (
	"math"
	"math/big"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

// Decimal fields of an ISO duration can carry their own sign and saturate.
// In the ordinary notation the sign belongs to the entire duration and a
// field outside Long's positive range is invalid.
type DurationInteger uint8

const (
	DurationPlainInteger DurationInteger = iota
	DurationISOInteger
)

func (parser DurationInteger) integer(text string) (magnitude int64, index, sign int, overflow bool) {
	sign = 1
	limit := int64(math.MaxInt64)
	if parser == DurationISOInteger {
		limit = maxMillis
		if len(text) > 0 && (text[0] == '+' || text[0] == '-') {
			index++
			if text[0] == '-' {
				sign = -1
			}
		}
	}
	for index < len(text) && text[index] >= '0' && text[index] <= '9' {
		digit := int64(text[index] - '0')
		if magnitude > (limit-digit)/10 {
			magnitude = limit
			overflow = true
		} else {
			magnitude = magnitude*10 + digit
		}
		index++
	}
	return
}

// Keep fifteen fractional digits. Consume further digits without allowing
// input length to increase the precision or size of the arithmetic.
const fractionScale int64 = 1_000_000_000_000_000

func durationFraction(text string) (int64, int) {
	scale := fractionScale
	var value int64
	n := 0
	for n < len(text) && text[n] >= '0' && text[n] <= '9' {
		scale /= 10
		value += int64(text[n]-'0') * scale
		n++
	}
	return value, n
}

func parseDurationComponent(text string, unit DurationUnit, parser DurationInteger) Duration {
	n, end, sign, overflow := parser.integer(text)
	if overflow && parser == DurationPlainInteger {
		durationError("Duration component exceeds Long range")
	}
	value := DurationOf(n, unit)
	if end < len(text) && text[end] == '.' {
		frac, _ := durationFraction(text[end+1:])
		// Round the fractional part to nanoseconds before combining it
		// with a potentially millisecond-backed integral component.
		product := new(big.Int).Mul(big.NewInt(frac), big.NewInt(durationFactors[unit]))
		product.Add(product, big.NewInt(fractionScale/2))
		product.Quo(product, big.NewInt(fractionScale))
		value = value.Add(DurationOf(product.Int64(), DurationUnitNanoseconds))
	}
	if sign < 0 {
		return value.Negate()
	}
	return value
}

func durationSuffix(text string, start int) string {
	if start == 0 {
		return text
	}
	units := text16.Units(text)
	if start < 0 || start > len(units) {
		panic(NewIndexOutOfBoundsException(nil, nil))
	}
	return text16.Text(units[start:])
}

func (parser DurationInteger) Parse(text string, start int, finish func(int, int, bool)) int64 {
	value, n, sign, overflow := parser.integer(durationSuffix(text, start))
	finish(start+n, sign, overflow)
	return value
}
func ParseDurationFraction(text string, start int, finish func(int)) int64 {
	value, n := durationFraction(durationSuffix(text, start))
	finish(start + n)
	return value
}
