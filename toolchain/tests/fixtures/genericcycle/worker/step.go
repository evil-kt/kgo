package worker

import (
	"cmp"
	"example.org/genericcycle/library"
)

type Pair[A, B any] struct {
	Left  A
	Right B
}

func (p Pair[A, B]) Swap() Pair[B, A] { return Pair[B, A]{p.Right, p.Left} }

type Number interface{ ~int | ~int32 | ~int64 }

func Double[T Number](x T) T { return x + x }
func Zero[T any]() T         { var z T; return z }
func Largest[kgoimpl cmp.Ordered](p0 kgoimpl, tail ...kgoimpl) kgoimpl {
	for _, x := range tail {
		if x > p0 {
			p0 = x
		}
	}
	return p0
}
func Pack[p0 any, U any](n p0, s U) Pair[p0, U] { return Pair[p0, U]{n, s} }
func Step(v int) int                            { return library.Keep(Double(v)) }
