// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

// Result is Kotlin's kotlin.Result<T> (S4-05): a success value or a failure exception, used through a pointer like a final class (a nullable
// Result is the nil pointer). It is a struct with both fields and no sum type: a failure has err set (the Throwable that `runCatching` caught)
// and the zero value, a success has err nil. The members of the stdlib (`map`, `fold`, `getOrThrow`, ...) are inline functions in
// stdlib/src/kotlin/Result.kt that read the fields through the methods below, so no generic method is needed (ADR-0003).
type Result[T any] struct {
	value T
	err   Throwable
}

// ResultSuccess is `Result.success(value)`.
func ResultSuccess[T any](value T) *Result[T] { return &Result[T]{value: value} }

// ResultFailure is `Result.failure(exception)`: the exception is kept as it is (the same object, `getOrThrow` throws it again).
func ResultFailure[T any](exception Throwable) *Result[T] { return &Result[T]{err: exception} }

// IsFailure is `isFailure`.
func (r *Result[T]) IsFailure() bool { return r.err != nil }

// Value is the value of a success; a failure has the zero value (the inline functions test IsFailure first).
func (r *Result[T]) Value() T { return r.value }

// Exception is `exceptionOrNull()`: the failure, nil for a success. It is a Throwable, so a nil one is a nil interface.
func (r *Result[T]) Exception() Throwable { return r.err }

// String is Kotlin's `toString`: `Success(5)` or `Failure(ArithmeticException: / by zero)`, the text of the value or the exception.
func (r *Result[T]) String() string {
	if r.err != nil {
		return "Failure(" + r.err.Error() + ")"
	}
	return "Success(" + ToString(r.value) + ")"
}

// Erase the type argument for Result<*> equality. A failure is distinct
// from a successful value that happens to be the same Throwable.
type resultPayload interface{ resultPayload() (any, bool) }

func (r *Result[T]) resultPayload() (any, bool) {
	if r.err != nil {
		return r.err, true
	}
	return Widen[any](r.value), false
}
func (r *Result[T]) Equals(other any) bool {
	that, ok := other.(resultPayload)
	if !ok || isNilValue(other) {
		return false
	}
	a, failure := r.resultPayload()
	b, failed := that.resultPayload()
	return failure == failed && ObjectEquals(a, b)
}
func (r *Result[T]) HashCode() int {
	value, _ := r.resultPayload()
	return ObjectHash(value)
}

// Result is covariant, including when a recover lambda widens the type
// parameter of an existing success. Keep the failure object unchanged.
func WidenResult[T, S any](result *Result[S]) *Result[T] {
	if result == nil {
		return nil
	}
	if result.err != nil {
		return ResultFailure[T](result.err)
	}
	return ResultSuccess(Widen[T](result.value))
}

func (*Result[T]) projectElements(source any) (any, bool) {
	payload, ok := source.(resultPayload)
	if !ok || isNilValue(payload) {
		return nil, false
	}
	value, failed := payload.resultPayload()
	if failed {
		return ResultFailure[T](value.(Throwable)), true
	}
	return ResultSuccess(Widen[T](value)), true
}
