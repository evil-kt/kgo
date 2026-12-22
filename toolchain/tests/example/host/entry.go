package host

import calc "demo.local/mixed/compute"

type Token struct{ Value int }

func (t Token) Twice() int  { return 2 * t.Value }
func MakeToken(n int) Token { return Token{Value: n} }

var calls int

func Calls() int      { return calls }
func Base(n int) int  { calls++; return n * 2 }
func Entry(n int) int { return calc.Adjust(n) }
func Bounce(n int) int {
	if n <= 0 {
		return 0
	}
	return calc.Ping(n-1) + 1
}
