package rt

import (
	"math"
	"testing"
)

func TestIntegralTimeMarkDoesNotRoundIntermediateOffsets(t *testing.T) {
	var now int64
	source := NewTimeSource(DurationUnitNanoseconds, func() int64 { return now }, nil)
	start := source.Mark()
	quarter := int64(math.MaxInt64 / 4)
	displacement := DurationOf(quarter, DurationUnitNanoseconds)
	ahead := start.Add(displacement).Add(displacement)
	now = 2 * quarter
	here := source.Mark()
	if !ahead.Equals(here) || ahead.HashCode() != here.HashCode() || ahead.Elapsed() != 0 {
		t.Fatalf("offset lost precision, %s", ahead.Since(here))
	}
}

func TestTimeMarkCustomUnitAndSaturation(t *testing.T) {
	for unit := DurationUnitNanoseconds; unit <= DurationUnitDays; unit++ {
		now := int64(math.MaxInt64 - 900)
		source := NewTimeSource(unit, func() int64 { return now }, nil)
		first := source.Mark()
		now += 600
		current := source.Mark()
		delta := DurationOf(600, unit)
		if first.Elapsed() != delta || !first.Add(delta).Equals(current) {
			t.Fatalf("%v elapsed %s", unit, first.Elapsed())
		}
		if unit > DurationUnitNanoseconds {
			tiny := DurationOf(1, DurationUnitNanoseconds)
			adjusted := current.Sub(tiny)
			if current.Since(adjusted) != tiny || !adjusted.Add(tiny).Equals(current) {
				t.Fatalf("sub-tick difference %v", unit)
			}
		}
		future := first.Add(InfiniteDuration)
		if !future.Equals(current.Add(InfiniteDuration)) || future.Elapsed() != -InfiniteDuration {
			t.Fatalf("infinity in %v", unit)
		}
	}
}

func TestDurationMixedStorageRounding(t *testing.T) {
	large := DurationOf(maxNanos/1_000_000+2, DurationUnitMilliseconds)
	nano := DurationOf(1, DurationUnitNanoseconds)
	for _, d := range []Duration{large, large.Negate()} {
		if d.Sub(nano) != d || d.Add(nano) != d {
			t.Fatal("rounded full sum", d)
		}
	}
}
