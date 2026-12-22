package rt

func NativePairError[T any](v T, err error) *Pair[T, GoError] { return MakePair(v, WrapError(err)) }
func NativeTripleError[T, U any](v T, u U, err error) *Triple[T, U, GoError] {
	return MakeTriple(v, u, WrapError(err))
}
func NativeBytesError(v []byte, err error) *Pair[[]int8, GoError] {
	return NativePairError(Int8s(v), err)
}
func NativeInt32Error(v int32, err error) *Pair[int, GoError] { return NativePairError(int(v), err) }
