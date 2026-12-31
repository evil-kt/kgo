package bounds

type Number interface{ ~int | ~int64 | float64 }
type Bytes = []byte
type Value interface{ Number | string | Bytes }
type Key interface {
	Value
	comparable
}
type Strict interface {
	Number
	int | float64
}
type Code int
type Other int
type Narrow interface{ Code | string }
type Cell[T Key] struct{ Value T }
