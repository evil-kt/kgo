package api

import (
	"errors"
	"sample.test/sets/bounds"
)

type private interface{ bounds.Value | bool }

func Choose[T private](defaultValue ...T) T {
	if len(defaultValue) > 0 {
		return defaultValue[0]
	}
	var zero T
	return zero
}

func Keep[T bounds.Key](x T) T                             { return x }
func Strict[T bounds.Strict](x T) T                        { return x }
func Exact[T bounds.Narrow](x T) T                         { return x }
func Both[A bounds.Key, B ~bool | string](a A, b B) (A, B) { return a, b }
func Slot[T bounds.Key](v T) bounds.Cell[T]                { return bounds.Cell[T]{Value: v} }
func Load[T ~int | ~string](fail bool, value T) (T, error) {
	if fail {
		return value, errors.New("test")
	}
	return value, nil
}
func First[S ~[]E, E bounds.Key](s S) E       { return s[0] }
func Bytes[T ~[]byte](v T) T                  { return v }
func Width[T int32 | uint32 | uintptr](x T) T { return x }
func Empty[T interface {
	int
	string
}](x T) T {
	return x
}

type Bag struct{ Items []int }

func MakeBag() Bag                          { return Bag{} }
func Same[T comparable](left, right T) bool { return left == right }
func Index() map[string]int                 { return map[string]int{} }
