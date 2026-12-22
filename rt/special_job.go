package rt

import "context"

// NonCancellable is both a Job and a context element. It is always active,
// never starts a worker, cannot be joined and never retains listeners.
type nonCancellableJob struct{ job }

var NonCancellable Job = &nonCancellableJob{job{
	scope: &Scope{ctx: context.Background(), standalone: true},
	done:  make(chan struct{}),
}}

func (*nonCancellableJob) Start() bool                   { return false }
func (*nonCancellableJob) Cancel()                       {}
func (*nonCancellableJob) IsActive() bool                { return true }
func (*nonCancellableJob) IsCompleted() bool             { return false }
func (*nonCancellableJob) IsCancelled() bool             { return false }
func (*nonCancellableJob) String() string                { return "NonCancellable" }
func (*nonCancellableJob) Join(context.Context)          { cannotJoinNonCancellable() }
func (*nonCancellableJob) CancelAndJoin(context.Context) { cannotJoinNonCancellable() }
func cannotJoinNonCancellable() {
	panic(NewUnsupportedOperationException(Ptr("This job is always active"), nil))
}

type CopyableThrowable[T any] interface{ CreateCopy() T }

type CompletionHandlerException interface {
	RuntimeException
	isCompletionHandlerException()
}
type CompletionHandlerExceptionBase struct{ RuntimeExceptionBase }

func (*CompletionHandlerExceptionBase) isCompletionHandlerException() {}
func (*CompletionHandlerExceptionBase) Kind() string                  { return "CompletionHandlerException" }
func NewCompletionHandlerException(message string, cause Throwable) CompletionHandlerException {
	e := new(CompletionHandlerExceptionBase)
	InitThrowable(&e.ThrowableBase, e, &message, cause)
	return e
}
