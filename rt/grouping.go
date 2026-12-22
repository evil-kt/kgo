package rt

// A grouping is lazy, including its source. Each terminal traversal requests
// a fresh iterator so edits to a mutable source are visible on the next call.
type Grouping[T, K any] struct {
	SourceIterator func() Iterator[T]
	KeyOf          func(T) K
}

func NewGrouping[T, K any](source func() Iterator[T], key func(T) K) *Grouping[T, K] {
	return &Grouping[T, K]{source, key}
}
