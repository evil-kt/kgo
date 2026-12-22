package geo

import (
	"bytes"
	"io"
)

type Hook func(int) int

func (h Hook) Twice(v int) int { return h(h(v)) }
func Run(h Hook, v int) int    { return h(v) }
func ReadX(p *Point) *int32 {
	if p == nil {
		return nil
	}
	return &p.X
}
func ReadY(p *Point) *int {
	if p == nil {
		return nil
	}
	return &p.Y
}
func Nil() io.Reader             { return nil }
func TypedNil() io.Reader        { var p *bytes.Buffer; return p }
func IsNil(r io.Reader) bool     { return r == nil }
func I32(n int32) int32          { return n }
func NewFrame(p Point) Frame     { return Frame{P: p} }
func PointsCount(p []Point) int  { return len(p) }
func ChangePoints(p []Point)     { p[0].X++ }
func Produce() (int, int, error) { return 1, 4, nil }

type Transformer interface {
	Transform(items []string) []string
}

func Dispatch(t Transformer, items []string) []string { return t.Transform(items) }

func DispatchNil(t Transformer) []string  { return t.Transform(nil) }
func NamesPair(ok bool) ([]string, error) { return Names(), nil }
