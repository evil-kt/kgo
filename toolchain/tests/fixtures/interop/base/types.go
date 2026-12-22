// Package original deliberately has a package name distinct from the path.
package original

type Table map[string][]string
type Record struct {
	Value int
	Next  *Record
}

func (r Record) Text() string   { return "record" }
func (r *Record) Add(n int) int { r.Value += n; return r.Value }

type Transform func(int) int

func (f Transform) Twice(n int) int { return f(f(n)) }

type Box[T any] struct{ Item T }
type Reader interface{ Text() string }

// No path from an API signature should expose this type or any function.
type Unrelated struct{ HiddenByReachability int }

func NotImported() int { return -1 }
