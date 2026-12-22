package rt

import (
	"fmt"
	"iter"
	"math"
)

type ordinal interface {
	int | int64 | int32 | uint | uint64
}
type stride interface{ int | int64 }

// A range is also a progression. Start and Last are inclusive, and Last
// is always reachable from Start by Stride when the progression is nonempty.
type Progression[T ordinal, S stride] struct {
	Start, Last T
	Stride      S
	rangeValue  bool
}

type IntRange = Progression[int, int]
type LongRange = Progression[int64, int64]
type CharRange = Progression[rune, int]
type UIntRange = Progression[uint, int]
type ULongRange = Progression[uint64, int64]

func NewRange[T ordinal, S stride](a, b T) *Progression[T, S] {
	return &Progression[T, S]{a, b, 1, true}
}
func EmptyRange[T ordinal, S stride]() *Progression[T, S] {
	var zero T
	switch any(zero).(type) {
	case uint, uint64:
		return NewRange[T, S](ordinalMax[T](), 0)
	}
	return NewRange[T, S](1, 0)
}
func Until[T ordinal, S stride](a, b T) *Progression[T, S] {
	if b == ordinalMin[T]() {
		return EmptyRange[T, S]()
	}
	return NewRange[T, S](a, b-1)
}
func ordinalMin[T ordinal]() T {
	var zero T
	switch any(zero).(type) {
	case int:
		return any(int(math.MinInt32)).(T)
	case int64:
		return any(int64(math.MinInt64)).(T)
	}
	return zero
}
func ordinalMax[T ordinal]() T {
	var zero T
	switch any(zero).(type) {
	case int:
		return any(int(math.MaxInt32)).(T)
	case int64:
		return any(int64(math.MaxInt64)).(T)
	case int32:
		return any(rune(0xffff)).(T)
	case uint:
		return any(uint(math.MaxUint32)).(T)
	case uint64:
		return any(uint64(math.MaxUint64)).(T)
	}
	return zero
}

// Differences are unsigned. In particular Min..Max has a representable
// difference even when no signed subtraction can hold it.
func ProgressionFrom[T ordinal, S stride](a, b T, step S) *Progression[T, S] {
	_, intStep := any(step).(int)
	if step == 0 || intStep && int64(step) == math.MinInt32 || int64(step) == math.MinInt64 {
		panic(NewIllegalArgumentException(Ptr("Step must be non-zero and have a representable magnitude."), nil))
	}
	if step > 0 && a < b {
		b -= T((uint64(b) - uint64(a)) % uint64(step))
	}
	if step < 0 && a > b {
		b += T((uint64(a) - uint64(b)) % uint64(-step))
	}
	return &Progression[T, S]{a, b, step, false}
}

func (p *Progression[T, S]) Empty() bool {
	return p.Stride > 0 && p.Start > p.Last || p.Stride < 0 && p.Start < p.Last
}
func (p *Progression[T, S]) Contains(v T) bool {
	if p.Empty() {
		return false
	}
	if p.Stride < 0 {
		return v <= p.Start && v >= p.Last && (uint64(p.Start)-uint64(v))%uint64(-p.Stride) == 0
	}
	return v >= p.Start && v <= p.Last && (uint64(v)-uint64(p.Start))%uint64(p.Stride) == 0
}
func (p *Progression[T, S]) Exclusive() T {
	if p.Last == ordinalMax[T]() {
		panic(NewIllegalStateException(Ptr("Range end is the maximum value."), nil))
	}
	return p.Last + 1
}
func (p *Progression[T, S]) Step(n S) *Progression[T, S] {
	if n <= 0 {
		panic(NewIllegalArgumentException(Ptr(fmt.Sprintf("Step must be positive, was: %d.", n)), nil))
	}
	if p.Stride < 0 {
		n = -n
	}
	return ProgressionFrom(p.Start, p.Last, n)
}
func (p *Progression[T, S]) Reverse() *Progression[T, S] {
	return ProgressionFrom(p.Last, p.Start, -p.Stride)
}
func (p *Progression[T, S]) All() iter.Seq[T] {
	return func(yield func(T) bool) {
		if p.Empty() {
			return
		}
		for v := p.Start; ; v += T(p.Stride) {
			if !yield(v) || v == p.Last {
				return
			}
		}
	}
}
func (p *Progression[T, S]) Hint() int {
	if p.Empty() {
		return 0
	}
	a, b, step := p.Start, p.Last, p.Stride
	if step < 0 {
		a, b, step = b, a, -step
	}
	n := (uint64(b) - uint64(a)) / uint64(step)
	if n >= 1<<20 {
		return 0
	}
	return int(n) + 1
}
func (p *Progression[T, S]) String() string {
	a, b := ToString(p.Start), ToString(p.Last)
	if p.rangeValue {
		return a + ".." + b
	}
	if p.Stride < 0 {
		return fmt.Sprintf("%s downTo %s step %d", a, b, -p.Stride)
	}
	return fmt.Sprintf("%s..%s step %d", a, b, p.Stride)
}
func (p *Progression[T, S]) Equals(v any) bool {
	q, ok := v.(*Progression[T, S])
	if !ok || q == nil {
		return false
	}
	return p.Empty() && q.Empty() || p.Start == q.Start && p.Last == q.Last && p.Stride == q.Stride
}
func (p *Progression[T, S]) HashCode() int {
	if p.Empty() {
		return -1
	}
	n := HashCombine(HashCode(p.Start), HashCode(p.Last))
	return HashCombine(n, HashCode(p.Stride))
}
func (p *Progression[T, S]) Iterator() Iterator[T] {
	return &progressionIter[T, S]{p.Start, p.Last, p.Stride, !p.Empty()}
}

type progressionIter[T ordinal, S stride] struct {
	next, end T
	step      S
	more      bool
}

func (i *progressionIter[T, S]) HasNext() bool { return i.more }
func (i *progressionIter[T, S]) Next() T {
	if !i.more {
		panic(NewNoSuchElementException(nil, nil))
	}
	value := i.next
	if i.next == i.end {
		i.more = false
	} else {
		i.next += T(i.step)
	}
	return value
}

func SliceProgression[T any](xs []T, p *IntRange) []T {
	if p.Empty() {
		return []T{}
	}
	return append([]T{}, checkedSlice(xs, p.Start, p.Last+1)...)
}
func (p *Progression[T, S]) FirstValue() T {
	if p.Empty() {
		panic(NewNoSuchElementException(nil, nil))
	}
	return p.Start
}
func (p *Progression[T, S]) LastValue() T {
	if p.Empty() {
		panic(NewNoSuchElementException(nil, nil))
	}
	return p.Last
}

func (p *Progression[T, S]) StartValue() T   { return p.Start }
func (p *Progression[T, S]) EndInclusive() T { return p.Last }

type ClosedRange[T any] interface {
	StartValue() T
	EndInclusive() T
	Empty() bool
	Contains(T) bool
}
type OpenEndRange[T any] interface {
	StartValue() T
	Exclusive() T
	Empty() bool
	Contains(T) bool
}
type comparableRange[T any] struct {
	first, end T
	open       bool
}

func Closed[T any](a, b T) ClosedRange[T]     { return &comparableRange[T]{a, b, false} }
func Open[T any](a, b T) OpenEndRange[T]      { return &comparableRange[T]{a, b, true} }
func (r *comparableRange[T]) StartValue() T   { return r.first }
func (r *comparableRange[T]) EndInclusive() T { return r.end }
func (r *comparableRange[T]) Exclusive() T    { return r.end }
func (r *comparableRange[T]) Empty() bool {
	n := Compare(r.first, r.end)
	return n > 0 || r.open && n == 0
}
func (r *comparableRange[T]) Contains(x T) bool {
	if Compare(x, r.first) < 0 {
		return false
	}
	n := Compare(x, r.end)
	return n < 0 || !r.open && n == 0
}
func (r *comparableRange[T]) String() string {
	sep := ".."
	if r.open {
		sep = "..<"
	}
	return ToString(r.first) + sep + ToString(r.end)
}
func (r *comparableRange[T]) HashCode() int {
	if r.Empty() {
		return -1
	}
	return HashCombine(ObjectHash(r.first), ObjectHash(r.end))
}
func (r *comparableRange[T]) Equals(v any) bool {
	q, ok := v.(*comparableRange[T])
	return ok && q != nil && q.open == r.open && (r.Empty() && q.Empty() || Equals(q.first, r.first) && Equals(q.end, r.end))
}
func (p *Progression[T, S]) Random(r RandomSource) T {
	if p.Empty() {
		panic(NewNoSuchElementException(nil, nil))
	}
	if p.Stride != 1 {
		panic(NewIllegalArgumentException(Ptr("Expected range"), nil))
	}
	if x, ok := any(p.Start).(int); ok {
		high := any(p.Last).(int)
		if high < math.MaxInt32 {
			return T(r.IntRange(x, high+1))
		}
		if x > math.MinInt32 {
			return T(r.IntRange(x-1, high) + 1)
		}
		return T(r.NextInt())
	}
	if x, ok := any(p.Start).(int64); ok {
		high := any(p.Last).(int64)
		if high < math.MaxInt64 {
			return T(r.LongRange(x, high+1))
		}
		if x > math.MinInt64 {
			return T(r.LongRange(x-1, high) + 1)
		}
		return T(r.NextLong())
	}
	if _, ok := any(p.Start).(rune); ok {
		return T(r.IntRange(int(p.Start), int(p.Last)+1))
	}
	if x, ok := any(p.Start).(uint); ok {
		high := any(p.Last).(uint)
		if high < math.MaxUint32 {
			return T(r.UIntRange(x, high+1))
		}
		if x != 0 {
			return T(r.UIntRange(x-1, high) + 1)
		}
		return T(uint32(r.NextInt()))
	}
	x, high := uint64(p.Start), uint64(p.Last)
	if high < math.MaxUint64 {
		return T(r.ULongRange(x, high+1))
	}
	if x != 0 {
		return T(r.ULongRange(x-1, high) + 1)
	}
	return T(uint64(r.NextLong()))
}

func (p *Progression[T, S]) erasedIterator() Iterator[any] { return WidenIterator[any](p.Iterator()) }
