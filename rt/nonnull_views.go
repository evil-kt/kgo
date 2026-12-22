package rt

// Kotlin checks elements eagerly and returns the same collection. Nullable
// primitives and non-null primitives have different Go carriers. Adapt reads
// at the boundary so mutations, size changes and Kotlin identity stay live.
func checkPresent(v any, source any) {
	if isNullCollection(v) {
		panic(NewIllegalArgumentException(Ptr("null element found in "+ToString(source)+"."), nil))
	}
}
func nonNullValue[T, S any](v S) T {
	if isNullCollection(v) {
		NPE()
	}
	if same, ok := any(v).(T); ok {
		return same
	}
	return Widen[T](unbox(unOpt(v)))
}
func RequireList[T, S any](source *KList[S]) *KList[T] {
	for it := source.Iterator(); it.HasNext(); {
		checkPresent(it.Next(), source)
	}
	if result, ok := any(source).(*KList[T]); ok {
		return result
	}
	return WidenKListBy(source, nonNullValue[T, S])
}
func RequireIterable[T, S any](source Iterable[S]) Iterable[T] {
	if l, ok := source.(*KList[S]); ok {
		return RequireList[T](l)
	}
	for it := source.Iterator(); it.HasNext(); {
		checkPresent(it.Next(), source)
	}
	if result, ok := source.(Iterable[T]); ok {
		return result
	}
	return &presentIterable[T, S]{source}
}

type presentIterable[T, S any] struct{ source Iterable[S] }
type presentIterator[T, S any] struct{ source Iterator[S] }

func (p *presentIterable[T, S]) viewSource() any { return p.source }
func (p *presentIterable[T, S]) String() string  { return ToString(p.source) }
func (p *presentIterable[T, S]) Iterator() Iterator[T] {
	return &presentIterator[T, S]{p.source.Iterator()}
}
func (p *presentIterator[T, S]) HasNext() bool { return p.source.HasNext() }
func (p *presentIterator[T, S]) Next() T       { return nonNullValue[T](p.source.Next()) }

func RequireArray[T, S any](source []S) []T {
	for _, v := range source {
		checkPresent(v, source)
	}
	if result, ok := any(source).([]T); ok {
		return result
	}
	// A boxed zero/null slot cannot be reinterpreted as a Go value slot.
	values := AllocateArray[[]T](len(source))
	for i, v := range source {
		values[i] = nonNullValue[T](v)
	}
	return values
}
