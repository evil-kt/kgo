package rt

import (
	"fmt"
	"math"
	"math/big"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	minInstantSeconds int64 = -31557014167219200
	maxInstantSeconds int64 = 31556889864403199
)

type Instant struct {
	Seconds int64
	Nano    int
}

var (
	MinimumInstant = &Instant{minInstantSeconds, 0}
	MaximumInstant = &Instant{maxInstantSeconds, 999999999}
	DistantPast    = &Instant{-3217862419201, 999999999}
	DistantFuture  = &Instant{3093527980800, 0}
)

func EpochSeconds(sec, nano int64) *Instant {
	delta := FloorDiv64(nano, 1e9)
	switch {
	case sec > maxInstantSeconds-delta:
		return &Instant{maxInstantSeconds, 999999999}
	case sec < minInstantSeconds-delta:
		return &Instant{minInstantSeconds, 0}
	default:
		return &Instant{sec + delta, int(FloorMod64(nano, 1e9))}
	}
}
func EpochMillis(ms int64) *Instant { return EpochSeconds(ms/1000, ms%1000*1000000) }
func (i *Instant) Millis() int64 {
	u := int64(i.Nano / 1e6)
	if i.Seconds > math.MaxInt64/1000 || i.Seconds == math.MaxInt64/1000 && u > math.MaxInt64%1000 {
		return math.MaxInt64
	}
	if i.Seconds < math.MinInt64/1000-1 || i.Seconds == math.MinInt64/1000-1 && u < 1000+math.MinInt64%1000 {
		return math.MinInt64
	}
	return i.Seconds*1000 + u
}
func (i *Instant) Add(d Duration) *Instant {
	if d.Infinite() {
		if d < 0 {
			return EpochSeconds(math.MinInt64, 0)
		}
		return EpochSeconds(math.MaxInt64, 0)
	}
	return EpochSeconds(i.Seconds+d.Long(DurationUnitSeconds), int64(i.Nano+d.NanosPart()))
}
func (i *Instant) Sub(d Duration) *Instant { return i.Add(d.Negate()) }
func (i *Instant) Since(other *Instant) Duration {
	n := new(big.Int).Mul(big.NewInt(i.Seconds-other.Seconds), big.NewInt(1e9))
	n.Add(n, big.NewInt(int64(i.Nano-other.Nano)))
	return fromLargeNanos(n)
}
func (i *Instant) CompareTo(x *Instant) int {
	if i.Seconds < x.Seconds {
		return -1
	}
	if i.Seconds > x.Seconds {
		return 1
	}
	return i.Nano - x.Nano
}
func (i *Instant) HashCode() int     { return int(int32(HashLong(i.Seconds) + 51*i.Nano)) }
func (i *Instant) Equals(v any) bool { o, ok := v.(*Instant); return ok && o != nil && *i == *o }
func (i *Instant) String() string {
	dt := time.Unix(i.Seconds, 0).UTC()
	year := dt.Year()
	ys := fmt.Sprintf("%04d", year)
	if year < 0 {
		ys = fmt.Sprintf("-%04d", -year)
	} else if year >= 10000 {
		ys = "+" + ys
	}
	return ys + dt.Format("-01-02T15:04:") + fmt.Sprintf("%02d", dt.Second()) + strings.TrimPrefix(fraction(0, i.Nano, 9, true), "0") + "Z"
}

var instantPattern = regexp.MustCompile(`^([+-]?[0-9]{4,10})-([0-9]{2})-([0-9]{2})[tT]([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\.([0-9]{1,9}))?([zZ]|[+-][0-9]{2}(?::[0-9]{2}(?::[0-9]{2})?)?)$`)

func parseDate(text string) *Instant {
	m := instantPattern.FindStringSubmatch(text)
	if m == nil {
		return nil
	}
	if (m[1][0] == '+' && len(m[1]) == 5) || (m[1][0] != '-' && m[1][0] != '+' && len(m[1]) != 4) {
		return nil
	}
	num := func(s string) int { n, _ := strconv.Atoi(s); return n }
	year, month, day := num(m[1]), num(m[2]), num(m[3])
	hour, minute, second := num(m[4]), num(m[5]), num(m[6])
	if (year == 0 && m[1][0] == '-') || year < -1000000001 || year > 1000000001 || month < 1 || month > 12 || day < 1 || day > 31 || hour > 23 || minute > 59 || second > 59 {
		return nil
	}
	nano := num(m[7] + strings.Repeat("0", 9-len(m[7])))
	offset := 0
	if z := m[8]; len(z) > 1 {
		hh, mm, ss := num(z[1:3]), 0, 0
		if len(z) >= 6 {
			mm = num(z[4:6])
		}
		if len(z) == 9 {
			ss = num(z[7:])
		}
		offset = hh*3600 + mm*60 + ss
		if offset > 18*3600 || mm >= 60 || ss >= 60 {
			return nil
		}
		if z[0] == '-' {
			offset = -offset
		}
	}
	dt := time.Date(year, time.Month(month), day, hour, minute, second, nano, time.UTC)
	if dt.Day() != day {
		return nil
	}
	sec := dt.Unix() - int64(offset)
	if sec < minInstantSeconds || sec > maxInstantSeconds {
		return nil
	}
	return &Instant{sec, nano}
}
func ParseInstant(text string, strict bool) *Instant {
	i := parseDate(text)
	if i == nil && strict {
		panic(NewIllegalArgumentException(Ptr("Invalid instant: "+text), nil))
	}
	return i
}

type KotlinClock interface{ Now() *Instant }

type Clock struct {
	start  *TimeMark
	origin *Instant
}

var SystemClock = &Clock{}

func (c *Clock) Now() *Instant {
	if c.start != nil {
		return c.origin.Add(c.start.Elapsed())
	}
	t := time.Now()
	return &Instant{t.Unix(), t.Nanosecond()}
}

type TimeSource struct {
	Unit         DurationUnit
	LongReader   func() int64
	DoubleReader func() float64
	mu           sync.Mutex
	epoch        time.Time
	synthetic    int64
	baseOnce     sync.Once
	base         int64
}

var MonotonicTime = &TimeSource{epoch: time.Now()}

func TestClockSource() *TimeSource { return &TimeSource{} }
func NewTimeSource(unit DurationUnit, read func() int64, real func() float64) *TimeSource {
	return &TimeSource{Unit: unit, LongReader: read, DoubleReader: real}
}
func (t *TimeSource) String() string {
	if t == MonotonicTime {
		return "TimeSource(time.Since())"
	}
	if t.LongReader == nil && t.DoubleReader == nil {
		return "TestTimeSource"
	}
	return "TimeSource(" + t.Unit.String() + ")"
}
func (t *TimeSource) Read() int64 {
	if t.LongReader != nil {
		return t.LongReader()
	}
	if !t.epoch.IsZero() {
		return int64(time.Since(t.epoch))
	}
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.synthetic
}
func (t *TimeSource) Advance(d Duration) {
	t.mu.Lock()
	defer t.mu.Unlock()
	n := d.wholeNanos()
	n.Add(n, big.NewInt(t.synthetic))
	if !n.IsInt64() || d.Infinite() {
		panic(NewIllegalStateException(Ptr("TestTimeSource overflow"), nil))
	}
	t.synthetic = n.Int64()
}
func (t *TimeSource) Mark() *TimeMark {
	if t.DoubleReader != nil {
		return &TimeMark{source: t, real: t.DoubleReader()}
	}
	reading := t.Read()
	if t.LongReader != nil {
		// Anchor the entire source at its first mark. Later reads may be
		// close to either signed limit without losing the low-order ticks.
		t.baseOnce.Do(func() { t.base = t.Read() })
		reading -= t.base
	}
	return &TimeMark{source: t, reading: reading}
}
func (t *TimeSource) AsClock(i *Instant) *Clock { return &Clock{t.Mark(), i} }

type TimeMark struct {
	source  *TimeSource
	reading int64
	real    float64
	offset  Duration
}

func (m *TimeMark) Elapsed() Duration { return m.source.Mark().Since(m) }
func (m *TimeMark) saturated() bool {
	return m.reading == math.MaxInt64 || m.reading == math.MinInt64
}

func (m *TimeMark) Add(d Duration) *TimeMark {
	next := *m
	if m.source.DoubleReader != nil {
		next.offset = m.offset.Add(d)
		return &next
	}
	if m.saturated() {
		if d.Infinite() && (m.reading < 0) != (d < 0) {
			durationError("An infinite mark cannot be displaced by the opposite infinity")
		}
		return &next
	}
	if d.Infinite() {
		next.reading = math.MaxInt64
		if d < 0 {
			next.reading = math.MinInt64
		}
		next.offset = 0
		return &next
	}
	// Keep the integral tick and the sub-tick remainder together. Adding
	// two large displacements as Duration first would round to milliseconds.
	scale := big.NewInt(durationFactors[m.source.Unit])
	total := new(big.Int).Mul(big.NewInt(m.reading), scale)
	total.Add(total, m.offset.wholeNanos())
	total.Add(total, d.wholeNanos())
	var ticks, rest big.Int
	ticks.QuoRem(total, scale, &rest)
	switch {
	case ticks.IsInt64():
		next.reading = ticks.Int64()
	case ticks.Sign() < 0:
		next.reading = math.MinInt64
	default:
		next.reading = math.MaxInt64
	}
	next.offset = 0
	if !next.saturated() {
		next.offset = DurationOf(rest.Int64(), DurationUnitNanoseconds)
	}
	return &next
}
func (m *TimeMark) Sub(d Duration) *TimeMark { return m.Add(d.Negate()) }
func (m *TimeMark) Since(other *TimeMark) Duration {
	if other.source != m.source {
		panic(NewIllegalArgumentException(Ptr("Different time sources"), nil))
	}
	if m.source.DoubleReader != nil {
		if m.offset == other.offset && m.offset.Infinite() {
			return 0
		}
		delta := DurationReal(m.real-other.real, m.source.Unit)
		shift := m.offset.Sub(other.offset)
		if delta == shift.Negate() {
			return 0
		}
		return delta.Add(shift)
	}
	if m.saturated() || other.saturated() {
		switch {
		case m.reading == other.reading:
			return 0
		case m.reading < other.reading:
			return -InfiniteDuration
		default:
			return InfiniteDuration
		}
	}
	ticks := new(big.Int).Sub(big.NewInt(m.reading), big.NewInt(other.reading))
	delta := fromLargeNanos(ticks.Mul(ticks, big.NewInt(durationFactors[m.source.Unit])))
	return delta.Add(m.offset.Sub(other.offset))
}
func (m *TimeMark) CompareTo(other *TimeMark) int { return m.Since(other).CompareTo(0) }
func (m *TimeMark) Equals(v any) bool {
	other, ok := v.(*TimeMark)
	return ok && other != nil && other.source == m.source && m.CompareTo(other) == 0
}
func (m *TimeMark) HashCode() int {
	if m.source.DoubleReader != nil {
		if m.offset.Infinite() {
			return m.offset.HashCode()
		}
		return DurationReal(m.real, m.source.Unit).Add(m.offset).HashCode()
	}
	return int(int32(m.offset.HashCode()*37 + HashLong(m.reading)))
}

type TimedValue[T any] struct {
	Value   T
	Elapsed Duration
}

func MeasureValue[T any](value T, d Duration) *TimedValue[T] { return &TimedValue[T]{value, d} }
func (t *TimedValue[T]) String() string {
	return "TimedValue(value=" + ToString(t.Value) + ", duration=" + t.Elapsed.String() + ")"
}

type timedResult interface{ timedResult() (any, Duration) }

func (t *TimedValue[T]) timedResult() (any, Duration) { return Widen[any](t.Value), t.Elapsed }
func (*TimedValue[T]) projectElements(source any) (any, bool) {
	m, ok := source.(timedResult)
	if !ok || isNilValue(m) {
		return nil, false
	}
	value, elapsed := m.timedResult()
	return TupleView(MeasureValue(Widen[T](value), elapsed), source.(tupleObject)), true
}
func (t *TimedValue[T]) Equals(other any) bool {
	o, ok := other.(timedResult)
	if !ok || isNilValue(o) {
		return false
	}
	value, elapsed := o.timedResult()
	return t.Elapsed == elapsed && ObjectEquals(Widen[any](t.Value), value)
}
func (t *TimedValue[T]) HashCode() int { return HashCombine(HashCode(t.Value), t.Elapsed.HashCode()) }
