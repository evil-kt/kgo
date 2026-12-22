package main

type Twice func(int) int

func (t Twice) Both(n int) int { return t(t(n)) }

type Work[T any] func(int) (T, error)
type Label struct{ ID int }

func (v Label) Text() string                      { return "from-Go" }
func message(s interface{ Text() string }) string { return s.Text() }
func WorkIt(fn Twice) int                         { return fn.Both(20) }
func Identity(f Twice) Twice                      { return f }
func Do[T any](f Work[T]) (T, error)              { return f(21) }
func localRoundTrip(x int) int                    { return Updated(x) }
