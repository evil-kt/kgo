// SPDX-License-Identifier: Apache-2.0
// Adapted from Kotlin 2.5.0 (Duration.kt and DurationUnit.kt) by the kgo contributors.
// Copyright 2010-2025 JetBrains s.r.o. and Kotlin Programming Language contributors.

// Duration follows the two precisions and rendering conventions of
// kotlin.time.Duration (Kotlin 2.5.0, Apache-2.0). The Go implementation
// uses checked integer arithmetic, including at the precision boundary.
package rt

import (
	"fmt"
	"math"
	"math/big"
	"regexp"
	"strconv"
	"strings"
)

type DurationUnit int

const (
	DurationUnitNanoseconds DurationUnit = iota
	DurationUnitMicroseconds
	DurationUnitMilliseconds
	DurationUnitSeconds
	DurationUnitMinutes
	DurationUnitHours
	DurationUnitDays
)

var durationFactors = [...]int64{1, 1000, 1000000, 1000000000, 60000000000, 3600000000000, 86400000000000}
var durationLabels = [...]string{"ns", "us", "ms", "s", "m", "h", "d"}

func (u DurationUnit) String() string {
	return [...]string{"NANOSECONDS", "MICROSECONDS", "MILLISECONDS", "SECONDS", "MINUTES", "HOURS", "DAYS"}[u]
}
func (u DurationUnit) Ordinal() int { return int(u) }

type Duration int64

const (
	ZeroDuration     Duration = 0
	InfiniteDuration Duration = math.MaxInt64
	maxMillis                 = int64(math.MaxInt64 / 2)
	maxNanos                  = maxMillis/1_000_000*1_000_000 - 1
)

func durationError(message string) { panic(NewIllegalArgumentException(Ptr(message), nil)) }
func fromMillis(ms int64) Duration {
	if ms >= maxMillis {
		return InfiniteDuration
	}
	if ms <= -maxMillis {
		return -InfiniteDuration
	}
	if ms >= -maxNanos/1_000_000 && ms <= maxNanos/1_000_000 {
		return Duration(ms * 2_000_000)
	}
	return Duration(ms<<1 | 1)
}
func fromLargeNanos(n *big.Int) Duration {
	if n.IsInt64() && n.Int64() >= -maxNanos && n.Int64() <= maxNanos {
		return Duration(n.Int64() << 1)
	}
	ms := new(big.Int).Quo(n, big.NewInt(1_000_000))
	if ms.IsInt64() {
		return fromMillis(ms.Int64())
	}
	if n.Sign() < 0 {
		return -InfiniteDuration
	}
	return InfiniteDuration
}
func DurationOf(n int64, unit DurationUnit) Duration {
	factor := durationFactors[unit]
	limit := maxNanos / factor
	if n >= -limit && n <= limit {
		return Duration(n * factor << 1)
	}
	if unit <= DurationUnitMilliseconds {
		return fromMillis(n / (1_000_000 / factor))
	}
	scale := factor / 1_000_000
	if n > maxMillis/scale {
		return InfiniteDuration
	}
	if n < -maxMillis/scale {
		return -InfiniteDuration
	}
	return fromMillis(n * scale)
}
func DurationReal(x float64, unit DurationUnit) Duration {
	n := rounded(x * float64(durationFactors[unit]))
	if n >= -float64(maxNanos) && n <= float64(maxNanos) {
		return DurationOf(int64(n), DurationUnitNanoseconds)
	}
	return fromMillis(RoundLong(x * (float64(durationFactors[unit]) / 1_000_000)))
}
func DurationConvert(value float64, source, target DurationUnit) float64 {
	if source >= target {
		return value * float64(durationFactors[source]/durationFactors[target])
	}
	return value / float64(durationFactors[target]/durationFactors[source])
}
func (d Duration) units() (int64, DurationUnit) {
	if d&1 != 0 {
		return int64(d >> 1), DurationUnitMilliseconds
	}
	return int64(d >> 1), DurationUnitNanoseconds
}
func (d Duration) wholeNanos() *big.Int {
	value, unit := d.units()
	return new(big.Int).Mul(big.NewInt(value), big.NewInt(durationFactors[unit]))
}
func (d Duration) Infinite() bool { return d == InfiniteDuration || d == -InfiniteDuration }
func (d Duration) Negative() bool { return d < 0 }
func (d Duration) Positive() bool { return d > 0 }
func (d Duration) Negate() Duration {
	if d&1 == 0 {
		return -d
	}
	return fromMillis(-int64(d >> 1))
}
func (d Duration) Absolute() Duration {
	if d < 0 {
		return d.Negate()
	}
	return d
}
func (d Duration) Add(x Duration) Duration {
	if d.Infinite() {
		if x.Infinite() && x != d {
			durationError("Summing infinite durations of different signs yields an undefined result.")
		}
		return d
	}
	if x.Infinite() {
		return x
	}
	if d&1 == 0 && x&1 == 0 {
		return DurationOf(int64(d>>1)+int64(x>>1), DurationUnitNanoseconds)
	}
	if d&1 != 0 && x&1 != 0 {
		return fromMillis(int64(d>>1) + int64(x>>1))
	}
	// With mixed storage, first add complete milliseconds. At a
	// magnitude where only milliseconds are representable, discard the
	// smaller operand's residue rather than rounding the entire sum.
	if d&1 == 0 {
		d, x = x, d
	}
	ns := int64(x >> 1)
	ms := int64(d>>1) + ns/1_000_000
	if ms < -maxNanos/1_000_000 || ms > maxNanos/1_000_000 {
		return fromMillis(ms)
	}
	return DurationOf(ms*1_000_000+ns%1_000_000, DurationUnitNanoseconds)
}
func (d Duration) Sub(x Duration) Duration { return d.Add(x.Negate()) }
func (d Duration) Multiply(n int) Duration {
	if d.Infinite() {
		if n == 0 {
			durationError("Multiplying an infinite duration by zero is undefined.")
		}
		if n < 0 {
			return d.Negate()
		}
		return d
	}
	return fromLargeNanos(new(big.Int).Mul(d.wholeNanos(), big.NewInt(int64(n))))
}
func (d Duration) Divide(n int) Duration {
	if n == 0 {
		if d == 0 {
			durationError("Dividing a zero duration by zero is undefined.")
		}
		if d < 0 {
			return -InfiniteDuration
		}
		return InfiniteDuration
	}
	if d.Infinite() {
		if n < 0 {
			return d.Negate()
		}
		return d
	}
	return fromLargeNanos(new(big.Int).Quo(d.wholeNanos(), big.NewInt(int64(n))))
}
func (d Duration) Scale(n float64) Duration {
	if n == math.Trunc(n) && n >= math.MinInt32 && n <= math.MaxInt32 {
		return d.Multiply(int(n))
	}
	_, u := d.units()
	return DurationReal(d.Double(u)*n, u)
}
func (d Duration) DivideReal(n float64) Duration {
	if n == math.Trunc(n) && n != 0 && n >= math.MinInt32 && n <= math.MaxInt32 {
		return d.Divide(int(n))
	}
	_, u := d.units()
	return DurationReal(d.Double(u)/n, u)
}
func (d Duration) Ratio(x Duration) float64 {
	_, a := d.units()
	_, b := x.units()
	u := max(a, b)
	return d.Double(u) / x.Double(u)
}
func (d Duration) CompareTo(x Duration) int {
	if x == d {
		return 0
	}
	if d == InfiniteDuration || x == -InfiniteDuration {
		return 1
	}
	if d == -InfiniteDuration || x == InfiniteDuration {
		return -1
	}
	if x&1 == d&1 {
		if d < x {
			return -1
		}
		return 1
	}
	return d.wholeNanos().Cmp(x.wholeNanos())
}
func (d Duration) Double(u DurationUnit) float64 {
	if d == InfiniteDuration {
		return math.Inf(1)
	}
	if d == -InfiniteDuration {
		return math.Inf(-1)
	}
	v, unit := d.units()
	return DurationConvert(float64(v), unit, u)
}
func (d Duration) Long(u DurationUnit) int64 {
	if d == InfiniteDuration {
		return math.MaxInt64
	}
	if d == -InfiniteDuration {
		return math.MinInt64
	}
	v, unit := d.units()
	return DurationConvertLong(v, unit, u)
}

// DurationConvertWrapping retains the low bits on integer overflow.
func DurationConvertWrapping(v int64, unit, u DurationUnit) int64 {
	if u >= unit {
		return v / (durationFactors[u] / durationFactors[unit])
	}
	return v * (durationFactors[unit] / durationFactors[u])
}

// DurationConvertLong saturates at the ends of the signed range.
func DurationConvertLong(v int64, unit, u DurationUnit) int64 {
	if u >= unit {
		return v / (durationFactors[u] / durationFactors[unit])
	}
	scale := durationFactors[unit] / durationFactors[u]
	if v > math.MaxInt64/scale {
		return math.MaxInt64
	}
	if v < math.MinInt64/scale {
		return math.MinInt64
	}
	return v * scale
}
func (d Duration) TruncateTo(u DurationUnit) Duration {
	if d.Infinite() {
		return d
	}
	value, storage := d.units()
	if u <= storage {
		return d
	}
	scale := durationFactors[u] / durationFactors[storage]
	return DurationOf(value-value%scale, storage)
}

func (d Duration) Int(u DurationUnit) int {
	return int(max(int64(math.MinInt32), min(int64(math.MaxInt32), d.Long(u))))
}
func (d Duration) NanosPart() int {
	if d.Infinite() {
		return 0
	}
	n, u := d.units()
	k := durationFactors[u]
	return int(n % (1_000_000_000 / k) * k)
}
func (d Duration) DelayMillis() int64 {
	if d <= 0 {
		return 0
	}
	// The millisecond representation, including infinity, is already
	// integral. Round the nanosecond representation up without overflowing.
	if n, u := d.units(); u == DurationUnitNanoseconds {
		return 1 + (n-1)/1_000_000
	}
	return d.Long(DurationUnitMilliseconds)
}
func (d Duration) HashCode() int { return HashLong(int64(d)) }
func fraction(value int64, part int, places int, iso bool) string {
	raw := strconv.FormatInt(value, 10)
	if part == 0 {
		return raw
	}
	digits := fmt.Sprintf("%0*d", places, part)
	count := len(strings.TrimRight(digits, "0"))
	if iso || count >= 3 {
		count = (count + 2) / 3 * 3
	}
	return raw + "." + digits[:count]
}
func (d Duration) String() string {
	if d == 0 {
		return "0s"
	}
	if d == InfiniteDuration {
		return "Infinity"
	}
	if d == -InfiniteDuration {
		return "-Infinity"
	}
	positive := d.Absolute()
	days := positive.Long(DurationUnitDays)
	h := positive.Long(DurationUnitHours) % 24
	m := positive.Long(DurationUnitMinutes) % 60
	s := positive.Long(DurationUnitSeconds) % 60
	n := positive.NanosPart()
	var parts []string
	if days != 0 {
		parts = append(parts, strconv.FormatInt(days, 10)+"d")
	}
	if h != 0 || days != 0 && (m != 0 || s != 0 || n != 0) {
		parts = append(parts, strconv.FormatInt(h, 10)+"h")
	}
	if m != 0 || (h != 0 || days != 0) && (s != 0 || n != 0) {
		parts = append(parts, strconv.FormatInt(m, 10)+"m")
	}
	if s != 0 || n != 0 {
		switch {
		case s != 0 || len(parts) > 0:
			parts = append(parts, fraction(s, n, 9, false)+"s")
		case n >= 1_000_000:
			parts = append(parts, fraction(int64(n/1_000_000), n%1_000_000, 6, false)+"ms")
		case n >= 1_000:
			parts = append(parts, fraction(int64(n/1_000), n%1_000, 3, false)+"us")
		default:
			parts = append(parts, strconv.Itoa(n)+"ns")
		}
	}
	text := strings.Join(parts, " ")
	if d >= 0 {
		return text
	}
	if len(parts) > 1 {
		return "-(" + text + ")"
	}
	return "-" + text
}
func (d Duration) ISO() string {
	a := d.Absolute()
	s := "PT"
	if d < 0 {
		s = "-PT"
	}
	if a.Infinite() {
		return s + "9999999999999H"
	}
	h := a.Long(DurationUnitHours)
	m := a.Long(DurationUnitMinutes) % 60
	sec := a.Long(DurationUnitSeconds) % 60
	n := a.NanosPart()
	if h != 0 {
		s += strconv.FormatInt(h, 10) + "H"
	}
	if m != 0 || h != 0 && (sec != 0 || n != 0) {
		s += strconv.FormatInt(m, 10) + "M"
	}
	if sec != 0 || n != 0 || h == 0 && m == 0 {
		s += fraction(sec, n, 9, true) + "S"
	}
	return s
}
func (d Duration) Format(unit DurationUnit, decimals int) string {
	if decimals < 0 {
		durationError("decimals must be non-negative")
	}
	if d.Infinite() {
		return d.String()
	}
	return strconv.FormatFloat(d.Double(unit), 'f', min(12, decimals), 64) + durationLabels[unit]
}

var durationPart = regexp.MustCompile(`^([0-9]+(?:\.[0-9]+)?)(ns|us|ms|s|m|h|d)`)
var isoDuration = regexp.MustCompile(`^P(?:([+-]?[0-9]+)D)?(?:T(?:([+-]?[0-9]+)H)?(?:([+-]?[0-9]+)M)?(?:([+-]?[0-9]+(?:\.[0-9]+)?)S)?)?$`)

func ParseDuration(s string, isoOnly bool) (v *Duration) {
	defer func() {
		if cause := recover(); cause != nil {
			if _, ok := cause.(IllegalArgumentException); !ok {
				panic(cause)
			}
			v = nil
		}
	}()
	negative := strings.HasPrefix(s, "-")
	signed := negative || strings.HasPrefix(s, "+")
	if signed {
		s = s[1:]
	}
	if s == "" {
		return nil
	}
	total := ZeroDuration
	if strings.HasPrefix(s, "P") {
		m := isoDuration.FindStringSubmatch(s)
		if m == nil || s == "P" || strings.HasSuffix(s, "T") {
			return nil
		}
		for i, value := range m[1:] {
			if value != "" {
				total = total.Add(parseDurationComponent(value, DurationUnitDays-DurationUnit(i), DurationISOInteger))
			}
		}
	} else if isoOnly {
		return nil
	} else if strings.EqualFold(s, "Infinity") {
		total = InfiniteDuration
	} else {
		allowSpace := !signed
		if signed && strings.HasPrefix(s, "(") && strings.HasSuffix(s, ")") {
			s = s[1 : len(s)-1]
			allowSpace = true
		}
		if s == "" {
			return nil
		}
		prev := DurationUnitDays + 1
		for s != "" {
			m := durationPart.FindStringSubmatch(s)
			if m == nil {
				return nil
			}
			unit := DurationUnit(0)
			for durationLabels[unit] != m[2] {
				unit++
			}
			if unit >= prev {
				return nil
			}
			prev = unit
			total = total.Add(parseDurationComponent(m[1], unit, DurationPlainInteger))
			s = s[len(m[0]):]
			if strings.Contains(m[1], ".") && s != "" {
				return nil
			}
			if allowSpace && s != "" {
				s = strings.TrimLeft(s, " ")
				if s == "" {
					return nil
				}
			}
		}
	}
	if negative {
		total = total.Negate()
	}
	return &total
}
func ReadDuration(text string, isoOnly bool) Duration {
	if d := ParseDuration(text, isoOnly); d != nil {
		return *d
	}
	if isoOnly {
		durationError("Invalid ISO duration string format: '" + text + "'.")
	}
	durationError("Invalid duration string format: '" + text + "'.")
	return 0
}
