package rt

import (
	"github.com/evil-kt/kgo/rt/internal/text16"
	"iter"
	"slices"
	"unicode/utf8"
)

// Snapshot keys before a map walk that may suspend. Values are still read
// when their iteration begins, like ordinary Go map range.
func RangeKeys[M ~map[K]V, K comparable, V any](m M) []K {
	keys := make([]K, 0, len(m))
	for k := range m {
		keys = append(keys, k)
	}
	return keys
}
func CollectKeys[T any](seq iter.Seq[T]) []T { return slices.Collect(seq) }
func CollectEntries[K, V any](seq iter.Seq2[K, V]) []*Pair[K, V] {
	var out []*Pair[K, V]
	for k, v := range seq {
		out = append(out, &Pair[K, V]{First: k, Second: v})
	}
	return out
}
func StringUnits(s string) []rune       { return text16.Units(s) }
func CharString(c rune) string          { return text16.Char(c) }
func JoinCharUnits(units []rune) string { return text16.Text(units) }
func TextCompare(a, b string) int       { return text16.Compare(a, b) }

// CanonicalText keeps ordinary strings allocation-free. Kotlin can also
// concatenate unpaired UTF-16 surrogates which together form a scalar.
func CanonicalText(value string) string {
	if utf8.ValidString(value) {
		return value
	}
	return text16.Text(text16.Units(value))
}
