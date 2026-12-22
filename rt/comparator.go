// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

// Comparator is Kotlin's kotlin.Comparator<T> (P-129): the Go interface of the method Compare(a, b T) int that a class or companion object of the user's
// code implements (its compare()). Negative: a comes first, zero: equal, positive: b comes first. A Go func is one through ComparatorFunc.
type Comparator[T any] interface {
	Compare(a, b T) int
}

// ComparatorFunc is the func value behind `Comparator<T> { a, b -> ... }` and a lambda given where a Comparator is expected (a SAM conversion).
type ComparatorFunc[T any] func(a, b T) int

// Compare calls the func.
func (f ComparatorFunc[T]) Compare(a, b T) int { return f(a, b) }

// Go func values are not comparable. A Kotlin comparator is a reference
// and reversing twice must restore the original comparator.
type comparatorClosure[T any] struct{ run func(T, T) int }

func (c *comparatorClosure[T]) Compare(a, b T) int { return c.run(a, b) }
func NewComparator[T any](compare func(T, T) int) Comparator[T] {
	return &comparatorClosure[T]{compare}
}

type reverseComparator[T any] struct{ source Comparator[T] }

func (c *reverseComparator[T]) Compare(a, b T) int { return c.source.Compare(b, a) }

// Natural and reverse order are singletons in Kotlin, including after
// a change of the static type parameter. Give all typed Go adapters the
// same two identity tokens.
type orderToken struct{ reverse bool }

var orderAscending = &orderToken{}
var orderDescending = &orderToken{true}

type standardOrder[T any] struct{ token *orderToken }

func (s standardOrder[T]) identitySource() any { return s.token }
func (s standardOrder[T]) Compare(a, b T) int {
	if s.token.reverse {
		return CompareValues(b, a)
	}
	return CompareValues(a, b)
}
func (s standardOrder[T]) Equals(other any) bool { return SameReference(s, other) }
func (s standardOrder[T]) HashCode() int {
	if s.token.reverse {
		return -1
	}
	return 1
}
func OrderedComparator[T any](reverse bool) Comparator[T] {
	if reverse {
		return standardOrder[T]{orderDescending}
	}
	return standardOrder[T]{orderAscending}
}
func ReverseComparator[T any](source Comparator[T]) Comparator[T] {
	if c, ok := source.(standardOrder[T]); ok {
		return OrderedComparator[T](!c.token.reverse)
	}
	if reverse, ok := source.(*reverseComparator[T]); ok {
		return reverse.source
	}
	return &reverseComparator[T]{source}
}
