package api

import (
	"demo.test/interop/aliases"
	"errors"
	"strconv"
)

type Row = aliases.Row
type NumberBox = aliases.Holder[int]
type Scale = aliases.Callback
type Index = aliases.Index

func NewRow() *Row                        { return &Row{Value: 1} }
func ValueRow() Row                       { return Row{Value: 2} }
func Next(r *Row) *Row                    { return r.Next }
func NewBox() *NumberBox                  { return &NumberBox{Item: 42} }
func Mapping() Index                      { return Index{"a": {"first", "second"}} }
func First(v aliases.Index) string        { return v["a"][0] }
func GetName(v aliases.TextReader) string { return v.Text() }

type Adding interface{ Add(int) int }
type Sibling interface{ Text() string }

func Describe(r interface{ String() string }) string                      { return r.String() }
func Name(r interface{ Text() string }) string                            { return r.Text() }
func Plus(r interface{ Add(x int) int }, n int) int                       { return r.Add(n) }
func Again(r interface{ Add(delta int) int }) interface{ Add(n int) int } { return r }
func Both(r interface {
	Adding
	Text() string
}) int {
	return r.Add(len(r.Text()))
}
func Direct(r interface {
	Text() string
	Add(n int) int
}) int {
	return r.Add(1)
}
func Opaque(v interface{ private() }) {}
func Hidden(v interface {
	publicLooking()
	Run()
}) {
}
func Empty(v interface{}) bool                                           { return v == nil }
func Narrow(c interface{ Adjust(int32, int32) int32 }, x, y int32) int32 { return c.Adjust(x, y) }
func Parts(c interface{ Split(int) (int, string) }, n int) string {
	a, b := c.Split(n)
	return strconv.Itoa(a) + b
}
func Failed(c interface{ Part(int) (int, error) }, n int) (int, error) { return c.Part(n) }

func Twice(f Scale, n int) int { return f.Twice(n) }

// Back returns nil when f is nil.
func Back(f aliases.Callback) Scale { return f }

// Absent returns nil.
func Absent() Scale    { return nil }
func Has(f Scale) bool { return f != nil }
func Many(n int, callbacks ...Scale) int {
	for _, f := range callbacks {
		n = f(n)
	}
	return n
}

type Owner struct{}

func (Owner) Run(n int, f Scale) int { return f(n) }

type Action[T any] func(int) (T, error)
type Count32 func(int32) int32
type Numbers func(uint32, uintptr) (uint32, uintptr)
type Formatter func(string, ...string) string
type Sum func(...int) int
type Err func(string) error

var Sentinel = errors.New("expected")

func Count(f Count32) int32               { return f(-2) }
func Metrics(f Numbers) (uint32, uintptr) { return f(1, 2) }
func Check(f Err) bool                    { return f("a") == Sentinel }
func Format(f Formatter) string           { return f("p", "a", "b") }
func Total(f Sum) int                     { return f(20, 22) + f() }
func Collect[T any](f Action[T]) ([]T, error) {
	a, err := f(21)
	return []T{a}, err
}

// Separate declared identities with identical Go method sets.
func AsSibling(s Sibling) Sibling                      { return s }
func AsAnonymous(s Sibling) interface{ Text() string } { return s }
func UsingReader(v aliases.TextReader) Sibling         { return v }

func Combine(a interface{ Add(n int) int }, b interface{ Text() string }) int {
	return a.Add(len(b.Text()))
}

// Kotlin keywords in Go parameter names must be escaped exactly once when
// the generated OrThrow and Result extensions forward their arguments.
type Storage interface {
	Put(key string, val int) error
}
type storage struct{}

func Store() Storage { return &storage{} }
func (*storage) Put(key string, val int) error {
	if key != "answer" || val != 42 {
		return Sentinel
	}
	return nil
}

// A router may accept an untyped argument and check the Go function type later.
type Visitor = func(int) error

func CallVisitor(handler any) bool {
	visit, ok := handler.(Visitor)
	return ok && visit(42) == nil && visit(0) == Sentinel
}

func CallVisitors(handlers ...any) bool {
	return len(handlers) == 2 && CallVisitor(handlers[0]) && CallVisitor(handlers[1])
}
