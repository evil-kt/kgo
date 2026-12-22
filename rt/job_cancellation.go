package rt

import "context"

// Kotlin distinguishes cancellation requested by a Job from an explicit
// CancellationException supplied by application code. Preserve the caller's
// exception unchanged, including when it is a timeout.
type JobCancellationException interface {
	CancellationException
	CancelledJob() Job
	isJobCancellationException()
}

type JobCancellationExceptionBase struct {
	CancellationExceptionBase
	owner Job
}

func (*JobCancellationExceptionBase) isJobCancellationException() {}
func (*JobCancellationExceptionBase) Kind() string                { return "JobCancellationException" }
func (e *JobCancellationExceptionBase) CancelledJob() Job         { return e.owner }

func NewJobCancellationException(message string, cause Throwable, owner Job) JobCancellationException {
	e := &JobCancellationExceptionBase{owner: owner}
	InitThrowable(&e.ThrowableBase, e, Ptr(message), cause)
	return e
}

func contextCancellation(ctx context.Context, message string, cause Throwable) CancellationException {
	if job := ContextGet[Job](ctx, JobKey); job != nil && job != NonCancellable {
		return NewJobCancellationException(message, cause, job)
	}
	return NewCancellationException(Ptr(message), cause)
}
