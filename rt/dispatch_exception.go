package rt

import "context"

// A direct call to a limiting dispatcher reports a rejected submission.
// The scheduler's ownership callback still receives the original cause.
type DispatchException interface {
	Exception
	isDispatchException()
}

type DispatchExceptionBase struct{ ExceptionBase }

func (*DispatchExceptionBase) isDispatchException() {}
func (*DispatchExceptionBase) Kind() string         { return "DispatchException" }

func NewDispatchException(cause Throwable, dispatcher, ctx context.Context) DispatchException {
	message := "Coroutine dispatcher " + lostValueText(dispatcher) + " threw an exception, context = " + lostValueText(ctx)
	err := new(DispatchExceptionBase)
	InitThrowable(&err.ThrowableBase, err, &message, cause)
	return err
}
