// SPDX-License-Identifier: Apache-2.0
// Adapted from Kotlin 2.5.0 (Random.kt and URandom.kt) by the kgo contributors.
// Copyright 2010-2021 JetBrains s.r.o. and Kotlin Programming Language contributors.

// The seeded stream, bounded rejection rules and byte ordering follow
// kotlin.random.Random and XorWowRandom (Kotlin 2.5.0, Apache-2.0).
// Copyright 2010-2018 JetBrains s.r.o. and Kotlin Programming Language contributors.
// Ported to Go for Kotlin/Go; the default stream uses Go's standard random source.
package rt

import (
	"math"
	"math/bits"
	"math/rand/v2"
	"sync"
)

// RandomSource also accepts generated subclasses of kotlin.random.Random.
// They embed the common operations and provide their own nextBits method.
type RandomSource interface {
	NextBits(int) int
	NextInt() int
	IntRange(int, int) int
	NextLong() int64
	LongRange(int64, int64) int64
	UIntRange(uint, uint) uint
	ULongRange(uint64, uint64) uint64
	NextDouble() float64
	DoubleRange(float64, float64) float64
	NextFloat() float32
	NextBoolean() bool
	AllBytes([]int8) []int8
	Bytes([]int8, int, int) []int8
	NextBytes(int) []int8
}

type Random struct {
	source func(int) int
	mu     sync.Mutex
	state  [5]uint32
	add    uint32
	seeded bool
}

var DefaultRandom = &Random{}

func CustomRandom(source func(int) int) *Random { return &Random{source: source} }

func SeedRandom(seed int64) *Random {
	a, b := uint32(seed), uint32(seed>>32)
	return xorWow([5]uint32{a, b, 0, 0, ^a}, a<<10^b>>4)
}
func XorWowRandom(x, y, z, w, v, addend int) *Random {
	return xorWow([5]uint32{uint32(x), uint32(y), uint32(z), uint32(w), uint32(v)}, uint32(addend))
}
func xorWow(state [5]uint32, addend uint32) *Random {
	if state == ([5]uint32{}) {
		panic(NewIllegalArgumentException(Ptr("Initial state must have a nonzero bit"), nil))
	}
	g := &Random{state: state, add: addend, seeded: true}
	for range 64 {
		g.word()
	}
	return g
}

func (g *Random) word() uint32 {
	if g.source != nil {
		return uint32(g.source(32))
	}
	if !g.seeded {
		return rand.Uint32()
	}
	g.mu.Lock()
	defer g.mu.Unlock()
	a, b := g.state[0], g.state[4]
	a ^= a >> 2
	copy(g.state[:], g.state[1:])
	g.state[4] = a ^ (a << 1) ^ b ^ (b << 4)
	g.add += 362437
	return g.state[4] + g.add
}
func (g *Random) NextBits(n int) int {
	if n < 0 || n > 32 {
		panic(NewIllegalArgumentException(Ptr("bitCount must be in 0..32"), nil))
	}
	if g.source != nil {
		return int(int32(g.source(n)))
	}
	return int(int32(g.word() >> (32 - n)))
}
func (g *Random) NextInt() int { return int(int32(g.word())) }
func invalidRandomRange()      { panic(NewIllegalArgumentException(Ptr("Random range is empty"), nil)) }
func (g *Random) IntRange(a, b int) int {
	if b <= a {
		invalidRandomRange()
	}
	n := uint32(int64(b) - int64(a))
	if n&(n-1) == 0 {
		return a + g.NextBits(bits.TrailingZeros32(n))
	}
	if n > 1<<31 {
		for {
			v := g.NextInt()
			if a <= v && v < b {
				return v
			}
		}
	}
	for {
		v := g.word() >> 1
		rem := v % n
		if v-rem+n-1 <= math.MaxInt32 {
			return a + int(rem)
		}
	}
}
func (g *Random) NextLong() int64 { return (int64(g.NextInt()) << 32) + int64(g.NextInt()) }
func (g *Random) LongRange(a, b int64) int64 {
	if b <= a {
		invalidRandomRange()
	}
	n := b - a
	if n <= 0 {
		for {
			v := g.NextLong()
			if a <= v && v < b {
				return v
			}
		}
	}
	if n&(n-1) == 0 {
		k := bits.TrailingZeros64(uint64(n))
		if k < 32 {
			return a + int64(g.NextBits(k))
		}
		if k == 32 {
			return a + int64(g.word())
		}
		return a + (int64(g.NextBits(k-32)) << 32) + int64(g.word())
	}
	for {
		v := int64(uint64(g.NextLong()) >> 1)
		rem := v % n
		if v-rem+n-1 >= 0 {
			return a + rem
		}
	}
}
func (g *Random) NextDouble() float64 {
	return (float64(g.NextBits(26))*(1<<27) + float64(g.NextBits(27))) / (1 << 53)
}
func (g *Random) DoubleRange(a, b float64) float64 {
	if !(b > a) {
		invalidRandomRange()
	}
	x := g.NextDouble()
	delta := b - a
	v := a + x*delta
	if math.IsInf(delta, 1) && !math.IsInf(a, 0) && !math.IsInf(b, 0) {
		half := x * (b/2 - a/2)
		v = a + half + half
	}
	if v >= b {
		return math.Nextafter(b, math.Inf(-1))
	}
	return v
}
func (g *Random) NextFloat() float32 { return float32(g.NextBits(24)) / (1 << 24) }
func (g *Random) NextBoolean() bool  { return g.NextBits(1) != 0 }
func (g *Random) Bytes(dst []int8, from, to int) []int8 {
	if from < 0 || from > to || to > len(dst) {
		invalidRandomRange()
	}
	for to-from >= 4 {
		word := g.word()
		for i := range 4 {
			dst[from+i] = int8(word >> (8 * i))
		}
		from += 4
	}
	tail := g.NextBits(8 * (to - from))
	for i := range to - from {
		dst[from+i] = int8(tail >> (i * 8))
	}
	return dst
}
func (g *Random) AllBytes(dst []int8) []int8 { return g.Bytes(dst, 0, len(dst)) }
func (g *Random) NextBytes(size int) []int8 {
	if size < 0 {
		invalidRandomRange()
	}
	return g.AllBytes(make([]int8, size))
}
func RandomItem[T any](a []T, random RandomSource) T {
	if len(a) == 0 {
		panic(NewNoSuchElementException(Ptr("Collection is empty."), nil))
	}
	return a[random.IntRange(0, len(a))]
}
func Shuffle[T any](a []T, random RandomSource) {
	for i := len(a) - 1; i > 0; i-- {
		j := random.IntRange(0, i+1)
		a[i], a[j] = a[j], a[i]
	}
}
func Shuffled[T any](a []T, random RandomSource) []T {
	out := append([]T{}, a...)
	Shuffle(out, random)
	return out
}

// Xoring the high bit maps the unsigned order onto the signed order, so
// seeded calls share Kotlin's signed range sampler and consume the same bits.
func (g *Random) UIntRange(from, until uint) uint {
	if until <= from {
		invalidRandomRange()
	}
	const sign uint32 = 1 << 31
	lower := int(int32(uint32(from) ^ sign))
	upper := int(int32(uint32(until) ^ sign))
	return uint(uint32(g.IntRange(lower, upper)) ^ sign)
}
func (g *Random) ULongRange(from, until uint64) uint64 {
	if until <= from {
		invalidRandomRange()
	}
	const sign uint64 = 1 << 63
	return uint64(g.LongRange(int64(from^sign), int64(until^sign))) ^ sign
}
func SampleRange[T ordinal, S stride](g RandomSource, p *Progression[T, S]) T {
	if p.Empty() {
		invalidRandomRange()
	}
	return p.Random(g)
}
