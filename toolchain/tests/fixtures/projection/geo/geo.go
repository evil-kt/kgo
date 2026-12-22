package geo

import "errors"

type Point struct {
	X    int32
	Y    int
	Next *Point
}
type Alias = Point
type Frame struct {
	P      Point
	Active bool
}
type Secret struct {
	X      int
	hidden []int
}
type Box[T any] struct{ Item T }
type Distance int
type Counter int

func (p Point) Plus(n int) Point               { p.Y += n; return p }
func (p *Point) Inc()                          { p.Y++ }
func New(x int32, y int) Point                 { return Point{X: x, Y: y} }
func Move(p *Point, n int)                     { p.Y += n }
func AliasOf(p Alias) Point                    { return p }
func Wrap[T any](x T) Box[T]                   { return Box[T]{x} }
func Unwrap[T any](x Box[T]) T                 { return x.Item }
func Apply(p Point, f func(Point) Point) Point { return f(p) }
func First(a []Point) Point                    { return a[0] }
func Points(p Point) []Point                   { return []Point{p} }
func HasSecret() Secret                        { return Secret{} }
func Parse(ok bool) (int32, error) {
	if !ok {
		return 7, errors.New("bad")
	}
	return 42, nil
}
func ParseOrThrow() string       { return "real" }
func ParseResult() int           { return 11 }
func Table() map[string]int      { return map[string]int{"key": 2} }
func Total(t map[string]int) int { return t["key"] }
func Names() []string            { return []string{"x", "y"} }
func Generic[T any](x T) T       { return x }

func Places(p Point) map[string]Point { return map[string]Point{"first": p} }
func Y(data map[string]Point) int     { return data["first"].Y }
func Saved(p *Point) func() int       { return func() int { return p.Y } }
