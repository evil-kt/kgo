package strutil

import (
	"github.com/evil-kt/kgo/rt"
	"github.com/evil-kt/kgo/rt/internal/text16"
	"iter"
)

func IgnoreCaseOrder() rt.Comparator[string] {
	return rt.ComparatorFunc[string](func(a, b string) int { return TextCompare(a, b, true) })
}

func TrimUnits(text string, chars []rune, left, right bool) string {
	units := text16.Units(text)
	keep := make(map[rune]bool, len(chars))
	for _, c := range chars {
		keep[c] = true
	}
	i, j := 0, len(units)
	if left {
		for i < j && keep[units[i]] {
			i++
		}
	}
	if right {
		for j > i && keep[units[j-1]] {
			j--
		}
	}
	return text16.Text(units[i:j])
}

// Only materialize the windows the downstream collector actually requests.
func TextWindows(text string, size, step int, partial bool) iter.Seq[string] {
	if size < 1 || step < 1 {
		panic(rt.NewIllegalArgumentException(rt.Ptr("Window size and step must be positive"), nil))
	}
	return func(yield func(string) bool) {
		units := text16.Units(text)
		for start := 0; start < len(units); {
			available := len(units) - start
			if !partial && size > available {
				return
			}
			if !yield(text16.Text(units[start : start+min(available, size)])) {
				return
			}
			if step >= available {
				return
			}
			start += step
		}
	}
}
