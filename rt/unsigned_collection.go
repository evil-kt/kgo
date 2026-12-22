package rt

import "slices"

// Kotlin's four unsigned array classes implement Collection. Sharing the
// slice keeps element writes visible across both interface projections.
func UnsignedCollection[T uint8 | uint16 | uint | uint64](values []T) Collection[T] {
	if values == nil {
		return nil
	}
	return SliceIterable[T](values)
}
func UnsignedContainsAll[T uint8 | uint16 | uint | uint64](values, wanted []T) bool {
	for _, x := range wanted {
		if !slices.Contains(values, x) {
			return false
		}
	}
	return true
}
