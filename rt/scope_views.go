package rt

import "context"

// A Kotlin class implementing CoroutineScope owns its context. Fetch it
// on use; it can have a computed getter. Unlike CoroutineScope(context),
// adapting this object must not silently give it a new parent Job.
type scopeSource interface{ CoroutineContext() context.Context }

var GlobalScope = &Scope{ctx: EmptyContext, standalone: true}

func ScopeView(source scopeSource) *Scope {
	if isNilValue(source) {
		return nil
	}
	return &Scope{owner: source}
}
func scopeWithContext(ctx context.Context) *Scope { return &Scope{ctx: ctx, standalone: true} }
func ScopePlus(scope *Scope, extra context.Context) *Scope {
	return scopeWithContext(ContextPlus(scope.Context(), extra))
}
func (s *Scope) managed() bool { return s.task != nil || s.owner != nil || s.standalone }
func (s *Scope) identitySource() any {
	if s != nil && s.owner != nil {
		return s.owner
	}
	return s
}
func (s *Scope) contextJob() Job {
	return ContextGet[Job](s.Context(), JobKey)
}
func defaultContext(ctx context.Context) context.Context {
	if elementsOf(ctx)[DispatcherKey] != nil {
		return ctx
	}
	return overlayElements(ctx, DispatchersDefault, nil)
}
func NewCoroutineContext(scope *Scope, extra context.Context) context.Context {
	return defaultContext(composeElements(scope.Context(), extra, nil, launchContext))
}

// Read a failure only after the completion channel has published it.
func (d *Deferred[T]) GetCompletionExceptionOrNull() Throwable {
	if !d.IsCompleted() {
		panic(NewIllegalStateException(Ptr("This job has not completed yet"), nil))
	}
	return d.outcome
}
func JobCancellation(j Job) CancellationException {
	job := j.base()
	if job.IsCompleted() {
		if c, ok := job.outcome.(CancellationException); ok {
			return c
		}
		if job.outcome != nil {
			return NewJobCancellationException("Job was cancelled", job.outcome, j)
		}
		return NewJobCancellationException("Job has completed normally", nil, j)
	}
	if job.scope.ctx.Err() != nil {
		return cancelledBy(job.scope.ctx)
	}
	panic(NewIllegalStateException(Ptr("Job is still active"), nil))
}
func EnsureJobActive(j Job) {
	if !j.IsActive() {
		panic(JobCancellation(j))
	}
}
func CancelChildrenWith(j Job, cause CancellationException) {
	for child := range JobChildren(j) {
		CancelJob(child, cause)
	}
}

type ExceptionHandler interface {
	context.Context
	HandleException(context.Context, Throwable)
}

func (h *FailureHandler) HandleException(ctx context.Context, cause Throwable) { h.handle(ctx, cause) }

// A transient builder receiver carries only the active Unconfined queue.
// The job tree and context elements still come from the declared scope.
func LaunchScope(ctx context.Context, s *Scope) *Scope {
	d, _ := contextDispatcher(ctx, nil).(*unconfinedDispatcher)
	if d == nil || !s.managed() {
		return s
	}
	return &Scope{current: d, owner: s.owner, standalone: s.standalone, task: s.task, ctx: s.ctx, cancel: s.cancel, supervisor: s.supervisor}
}

// ContextScope preserves a supplied context, even one without a job.
func ContextScope(ctx context.Context) *Scope { return scopeWithContext(ctx) }
