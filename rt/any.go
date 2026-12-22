package rt

import "strconv"

// Distinct instances must have distinct addresses. Go permits zero-sized
// allocations to share an address, so even a plain Kotlin Any owns one byte.
type anyInstance struct{ identity byte }

func NewAny() any { return &anyInstance{} }
func (o *anyInstance) String() string {
	return "kotlin.Any@" + strconv.FormatUint(uint64(uint32(HashCode(o))), 16)
}
