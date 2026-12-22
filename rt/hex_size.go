package rt

import (
	"math"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

// Counts are Kotlin Int values. The maximum product of a byte count and
// all its decorations fits uint64 even when the Int result overflows.
type hexSizing struct {
	line, group, groupSep, byteSep, prefix, suffix int
}

func (b *BytesHexFormat) sizing() hexSizing {
	return hexSizing{b.BytesPerLine, b.BytesPerGroup, text16.Length(b.GroupSeparator),
		text16.Length(b.ByteSeparator), text16.Length(b.BytePrefix), text16.Length(b.ByteSuffix)}
}
func (b hexSizing) size(n int) uint64 {
	if n <= 0 {
		return 0
	}
	breaks := (n - 1) / b.line
	groups := breaks*((b.line-1)/b.group) + (n-1)%b.line/b.group
	separators := n - 1 - breaks - groups
	return uint64(n)*(2+uint64(b.prefix)+uint64(b.suffix)) + uint64(breaks) +
		uint64(groups)*uint64(b.groupSep) + uint64(separators)*uint64(b.byteSep)
}
func (b hexSizing) maxBytes(length int) int {
	// Include a partial trailing byte in the allocation bound.
	lo, hi := 0, length/2+length%2
	for lo < hi {
		mid := lo + (hi-lo)/2
		if b.size(mid) < uint64(length) {
			lo = mid + 1
		} else {
			hi = mid
		}
	}
	return lo
}
func HexFormattedSize(n, line, group, groupSep, byteSep, prefix, suffix int) int {
	size := hexSizing{line, group, groupSep, byteSep, prefix, suffix}.size(n)
	if size > math.MaxInt32 {
		panic(NewIllegalArgumentException(Ptr("Result is too large"), nil))
	}
	return int(size)
}
func HexParsedSize(n, line, group, groupSep, byteSep, prefix, suffix int) int {
	return hexSizing{line, group, groupSep, byteSep, prefix, suffix}.maxBytes(n)
}
