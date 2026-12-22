package rt

import "strconv"

type NegativeArraySizeException interface {
	RuntimeException
	isNegativeArraySizeException()
}
type NegativeArraySizeExceptionBase struct{ RuntimeExceptionBase }

func (*NegativeArraySizeExceptionBase) isNegativeArraySizeException() {}
func (*NegativeArraySizeExceptionBase) Kind() string                  { return "NegativeArraySizeException" }
func NewNegativeArraySizeException(message *string, cause Throwable) NegativeArraySizeException {
	err := new(NegativeArraySizeExceptionBase)
	InitThrowable(&err.ThrowableBase, err, message, cause)
	return err
}

// A constant negative size is a runtime Kotlin exception even when the
// target language would reject it as a compile-time error.
func ArraySize(n int) int {
	if n < 0 {
		panic(NewNegativeArraySizeException(Ptr(strconv.Itoa(n)), nil))
	}
	return n
}
func ArrayCopyRange[T any](source []T, start, end int) []T {
	if end > len(source) {
		panic(NewIndexOutOfBoundsException(Ptr("toIndex exceeds array size"), nil))
	}
	values := checkedSlice(source, start, end)
	out := make([]T, len(values))
	copy(out, values)
	return OwnedArray(out)
}

// ArrayIndex materializes a Kotlin Int without moving the bounds check
// ahead of the actual read or write.
func ArrayIndex(value int) int { return int(int32(value)) }
