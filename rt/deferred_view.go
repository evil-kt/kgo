package rt

import "context"

// DeferredRef is the Kotlin read-only view of a job which may produce a
// value. A delegated implementation embeds this interface. A wider static
// type reuses the same job, cancellation, listener list and completion.
type DeferredRef[T any] interface {
	deferredAccess
	GetCompleted() T
	Await(context.Context) T
}

type deferredAccess interface {
	Job
	GetCompletionExceptionOrNull() Throwable
	resultAny() any
}

func (d *Deferred[T]) resultAny() any { return Erase(d.GetCompleted()) }

type deferredProjection[T any] struct{ deferredAccess }

func (d *deferredProjection[T]) projectedSource() any { return d.deferredAccess }
func (d *deferredProjection[T]) GetCompleted() T      { return Widen[T](d.resultAny()) }
func (d *deferredProjection[T]) Await(ctx context.Context) T {
	d.Start()
	if f, ok := ctx.(*Frame); ok && !d.IsCompleted() {
		d.base().awaitFrame(f, func() any { return d.GetCompleted() })
		var zero T
		return zero
	}
	if !d.IsCompleted() {
		d.base().wait(ctx)
	}
	return d.GetCompleted()
}

func ProjectDeferred[T any](value any) DeferredRef[T] {
	if isNilValue(value) {
		return nil
	}
	if same, ok := value.(DeferredRef[T]); ok {
		return same
	}
	v := unprojected(value)
	if same, ok := v.(DeferredRef[T]); ok {
		return same
	}
	if source, ok := v.(deferredAccess); ok {
		return &deferredProjection[T]{source}
	}
	castFail(value, "kotlinx.coroutines.Deferred")
	return nil
}
func IsJobType(v any, kind string, nullable bool) bool {
	if isNilValue(v) {
		return nullable
	}
	v = jobView(v)
	j, ok := v.(Job)
	if !ok {
		return false
	}
	if kind == "Job" {
		return true
	}
	_, future := v.(deferredAccess)
	if kind == "Deferred" {
		return future
	}
	if _, hidden := v.(interface{ readOnlyJob() }); hidden {
		return false
	}
	if j == NonCancellable {
		return false
	}
	task := j.base().scope.task
	if task == nil {
		return false
	}
	task.mu.Lock()
	manual := task.manual
	task.mu.Unlock()
	return manual && (kind == "CompletableDeferred") == future
}
func CastJob(v any, kind string, nullable, safe bool) Job {
	if !isNilValue(v) && IsJobType(v, kind, false) {
		return jobView(v).(Job)
	}
	if !safe && !(nullable && isNilValue(v)) {
		castFail(v, "kotlinx.coroutines."+kind)
	}
	return nil
}
func CastDeferred[T any](v any, kind string, nullable, safe bool) DeferredRef[T] {
	return ProjectDeferred[T](CastJob(v, kind, nullable, safe))
}

// A star projection can read the result or fail the job. If a caller
// explicitly casts it back, complete writes to the original typed cell.
type CompletableDeferredRef[T any] interface {
	DeferredRef[T]
	Complete(T) bool
	CompleteExceptionally(Throwable) bool
	completeAny(any) bool
}
type completableProjection[T any] struct{ *deferredProjection[T] }

func (d *Deferred[T]) completeAny(value any) bool { return d.Complete(Widen[T](value)) }
func (d *completableProjection[T]) completeAny(value any) bool {
	return d.deferredAccess.(interface{ completeAny(any) bool }).completeAny(value)
}
func (d *completableProjection[T]) Complete(value T) bool { return d.completeAny(Erase(value)) }
func (d *completableProjection[T]) CompleteExceptionally(cause Throwable) bool {
	return d.deferredAccess.(interface{ CompleteExceptionally(Throwable) bool }).CompleteExceptionally(cause)
}
func ProjectCompletableDeferred[T any](value any) CompletableDeferredRef[T] {
	if isNilValue(value) {
		return nil
	}
	if same, ok := value.(CompletableDeferredRef[T]); ok {
		return same
	}
	v := unprojected(value)
	if same, ok := v.(CompletableDeferredRef[T]); ok {
		return same
	}
	if source, ok := v.(deferredAccess); ok {
		if _, ok := v.(interface{ completeAny(any) bool }); ok {
			return &completableProjection[T]{&deferredProjection[T]{source}}
		}
	}
	castFail(v, "kotlinx.coroutines.CompletableDeferred")
	return nil
}
func CastCompletableDeferred[T any](v any, kind string, nullable, safe bool) CompletableDeferredRef[T] {
	return ProjectCompletableDeferred[T](CastJob(v, kind, nullable, safe))
}

func (j *job) awaitFailure() Throwable {
	if j.IsCompleted() {
		return j.outcome
	}
	if t := j.scope.task; t != nil {
		t.mu.Lock()
		defer t.mu.Unlock()
		if t.failure != nil {
			return t.failure
		}
		return t.cancellation
	}
	return nil
}

// This is a distinct job view. It shares the original job's lifetime and
// cancellation, but the implementation of complete cannot be recovered
// through a star projection or an Any round-trip.
type readOnlyDeferred[T any] struct{ DeferredRef[T] }

func (*readOnlyDeferred[T]) readOnlyJob() {}
func ReadOnlyDeferred[T any](value CompletableDeferredRef[T]) DeferredRef[T] {
	return &readOnlyDeferred[T]{value}
}
func (d *readOnlyDeferred[T]) String() string {
	return "ReadonlyDeferred(" + ToString(d.DeferredRef) + ")"
}
