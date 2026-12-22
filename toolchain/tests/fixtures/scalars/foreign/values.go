package foreign

import "strconv"

func NativeBits() int            { return strconv.IntSize }
func Wide() int                  { i := int64(1<<32 + 7); return int(i) }
func WideUnsigned() uint         { i := uint64(1<<32 + 8); return uint(i) }
func Astral() rune               { return '😀' }
func Echo(n int) int             { return n }
func Both() (string, int)        { return "x", Wide() }
func Invoke(f func(int) int) int { return f(Wide()) }
func Values() []int              { return []int{0, Wide()} }
func Symbols() []rune            { return []rune{Astral()} }
func Change(a []int)             { a[0] = Wide() }

type Item struct{ Count int }

func NewItem() *Item { return &Item{Count: Wide()} }
