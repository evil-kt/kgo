package native

import (
	"errors"
	"io"
	"strings"
)

type Row struct {
	Name  string
	Count int
}
type Labels []string

func (l Labels) First() string      { return l[0] }
func Named() Labels                 { return Labels{"alpha", "beta"} }
func Words() []string               { return make([]string, 2, 4) }
func Capitalize(xs []string)        { xs[0] = strings.ToUpper(xs[0]) }
func HasNil(s []string) bool        { return s == nil }
func AcceptAny(v any) bool          { x, ok := v.([]string); return ok && len(x) == 2 }
func CountRows(rows [][]string) int { return len(rows) }
func Record(rows [][]string)        { rows[1] = []string{"via Go"} }
func Table() map[string][]string    { return map[string][]string{"empty": {}, "nil": nil, "a": {"x"}} }
func Rows() []Row                   { return []Row{{"one", 1}, {"two", 2}} }
func Pointers() []*Row              { return []*Row{nil, {"two", 2}} }
func Readers() []io.Reader          { var p *strings.Reader; return []io.Reader{nil, p, strings.NewReader("")} }
func Header(present bool) *[]string {
	if !present {
		return nil
	}
	var s []string
	return &s
}
func Small() []int32                                   { return []int32{-2} }
func Unsigned() []uint32                               { return []uint32{42} }
func Addresses() []uintptr                             { return []uintptr{12} }
func Validate(v []int32, u []uint32, a []uintptr) bool { return v[0] == 9 && u[0] == 4 && a[0] == 3 }
func Partial() ([][]string, error)                     { return [][]string{nil, {"row"}}, errors.New("partial") }
func Process(values [][]string, call func([]string) []string) [][]string {
	for i, v := range values {
		values[i] = call(v)
	}
	return values
}
func Bytes(p []byte) []byte { p[0] = 255; return p }

type RowFunc[T any] func(int) (T, error)

func Collect[T any](fn RowFunc[T]) ([]T, error) {
	item, err := fn(21)
	return []T{item}, err
}
