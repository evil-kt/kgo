package rt

import "context"

// Callbacks may fail on the sender, during channel cancellation, or in a
// continuation whose delivery lost to cancellation. The last case has no
// synchronous caller and reports to its coroutine's exception handler.
type UndeliveredElementException interface {
	RuntimeException
	isUndeliveredElementException()
}
type UndeliveredElementExceptionBase struct{ RuntimeExceptionBase }

func (*UndeliveredElementExceptionBase) isUndeliveredElementException() {}
func (*UndeliveredElementExceptionBase) Kind() string                   { return "UndeliveredElementException" }
func NewUndeliveredElementException(message string, cause Throwable) UndeliveredElementException {
	e := new(UndeliveredElementExceptionBase)
	InitThrowable(&e.ThrowableBase, e, &message, cause)
	return e
}

// A throwing toString must not hide the original failure or skip cleanup.
func lostValueText(v any) (label string) {
	defer func() {
		if recover() != nil {
			label = "<unprintable>"
		}
	}()
	return ToString(v)
}
func (c *CoroutineChannel[T]) releaseLost(v T, earlier UndeliveredElementException) (failure UndeliveredElementException) {
	if c.undelivered == nil {
		return earlier
	}
	failure = earlier
	defer func() {
		if r := recover(); r != nil {
			cause := ToThrowable(r)
			if failure == nil {
				failure = NewUndeliveredElementException("Exception in undelivered element handler for "+lostValueText(v), cause)
			} else if failure.Cause() != cause {
				failure.AddSuppressed(cause)
			}
		}
	}()
	c.undelivered(v)
	return
}

func (c *CoroutineChannel[T]) discard(v T, reason Throwable) {
	if problem := c.releaseLost(v, nil); problem != nil {
		if reason != nil && reason != problem {
			problem.AddSuppressed(reason)
		}
		panic(problem)
	}
}
func (c *CoroutineChannel[T]) reportLost(ctx context.Context, v T) {
	if failure := c.releaseLost(v, nil); failure != nil {
		reportTaskFailure(ctx, failure)
	}
}
func (c *CoroutineChannel[T]) releaseValue(ctx context.Context, v T) func() {
	if c.undelivered == nil {
		return nil
	}
	return func() { c.reportLost(ctx, v) }
}
