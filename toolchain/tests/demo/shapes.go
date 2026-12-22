package geometry

type Point struct {
	X, Y   int32
	secret int
}
type Frame struct {
	Anchor   Point
	Color    string
	revision int
}
type Index map[int]Frame
type Batch []Frame

var events string

func pick() int           { events += "K"; return 2 }
func delta() int          { events += "R"; return 5 }
func table(m Index) Index { events += "M"; return m }
