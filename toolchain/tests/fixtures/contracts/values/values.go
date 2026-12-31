package values

import (
	"errors"
	"sync"
)

type Item struct{ Count int }

func Find() *Item                { return nil }
func NewItem() *Item             { return &Item{7} }
func Maybe() (*Item, error)      { return nil, nil }
func (p *Item) Next(n int) *Item { return nil }
func Poll() <-chan int           { return nil }
func C64(z complex64) complex64  { return z }

var Calls int

func Count() int { return Calls }
func Read(fail bool) (n int, text string, bits int32, item *Item, err error) {
	Calls++
	if fail {
		return 5, "partial", 8, nil, errors.New("failure")
	}
	return 6, "okay", 9, NewItem(), nil
}
func Four() (int, int, bool, string) { return 1, 2, true, "z" }

type Choice interface{ ~int | ~string }

func Echo[T Choice](val T) T            { return val }
func Number[T ~int | ~float64](val T) T { return val }
func Fields() struct {
	Name  string `json:"name"`
	Value int
} {
	return struct {
		Name  string `json:"name"`
		Value int
	}{"before", 42}
}
func Consume(r struct {
	Name  string `json:"name"`
	Value int
}) string {
	return r.Name
}
func Hidden() struct {
	Name  string
	extra int
} {
	panic("unreachable")
}
func Nested() map[string][]*Item { return map[string][]*Item{"test": {nil, NewItem()}} }
func Sized() map[string]int32    { return map[string]int32{"answer": 42} }
func ComplexRows() []complex128  { return []complex128{1 + 3i} }
func (p *Item) Many() (n int, valid bool, twice int, name string, err error) {
	return p.Count, true, p.Count * 2, "ok", nil
}

type Protected struct {
	mu   sync.Mutex
	Name string
}

func NewProtected() *Protected { return &Protected{Name: "kept"} }

type PointerOnly struct{ Mu *sync.Mutex }

type Envelope struct{ Guard Protected }

func EnvelopePtrValue() *Envelope { return &Envelope{} }
func (v *Protected) Set(s string) { v.mu.Lock(); defer v.mu.Unlock(); v.Name = s }
