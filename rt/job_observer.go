package rt

import (
	"container/list"
	"sync/atomic"
)

// Disposable is the Kotlin interface. A registration with a live job also
// belongs to the job's listener list, unlike the inert handle returned
// when the job was already finished.
type Disposable interface{ Dispose() }

func NewDisposable(fn func()) Disposable { return &DisposableHandle{dispose: fn} }

type Incomplete interface {
	IsActive() bool
	List() *NodeList
}
type NodeList struct{ list.List }
type jobRegistration struct {
	*DisposableHandle
	claimed atomic.Bool
}

func (*jobRegistration) IsActive() bool  { return true }
func (*jobRegistration) List() *NodeList { return nil }

// Completion and cancellation can race each other and Dispose. Claiming
// is independent of the job lock so that a handler can remove itself or
// register another handler on the same job.
func OnJobCompletion(j Job, fn func(Throwable)) Disposable {
	return OnJobCompletionAt(j, false, true, fn)
}
func OnJobCompletionAt(j Job, onCancelling, immediate bool, fn func(Throwable)) Disposable {
	if j == NonCancellable {
		return NewDisposable(func() {})
	}
	t := j.base().scope.task
	if t == nil {
		if !immediate && j.IsCompleted() {
			return NewDisposable(func() {})
		}
		return NewDisposable(j.base().listen(func(r outcome) { cause, _ := r.failure.(Throwable); fn(cause) }))
	}
	node := &jobRegistration{}
	run := func(failure Throwable) {
		if !node.claimed.CompareAndSwap(false, true) {
			return
		}
		defer func() {
			if v := recover(); v != nil {
				t.handlerFailed(ToThrowable(v))
			}
		}()
		fn(failure)
	}
	t.mu.Lock()
	if t.complete || onCancelling && t.job.scope.ctx.Err() != nil {
		cause := t.handlerCause()
		t.mu.Unlock()
		if immediate {
			fn(cause)
		}
		return NewDisposable(func() {})
	}
	remove := t.enqueueListener(func(r outcome) {
		cause, _ := r.failure.(Throwable)
		run(cause)
	})
	t.mu.Unlock()
	var stop func() bool
	if onCancelling {
		stop = onContextCancelled(t.job.scope.ctx, func() {
			t.mu.Lock()
			if t.complete {
				// For a normal completion, invoke handlers in list order.
				t.mu.Unlock()
				return
			}
			cause := t.handlerCause()
			t.mu.Unlock()
			run(cause)
		})
	}
	node.DisposableHandle = &DisposableHandle{dispose: func() {
		node.claimed.Store(true)
		remove()
		if stop != nil {
			stop()
		}
	}}
	return node
}

// Called with t.mu held.
func (t *task) handlerCause() Throwable {
	if t.complete {
		return t.job.outcome
	}
	if t.failure != nil {
		return t.failure
	}
	if t.cancellation != nil {
		return t.cancellation
	}
	return cancelledBy(t.job.scope.ctx)
}

// A manual Job has a direct caller of complete/cancel. Run all its
// handlers and finish detaching the job before rethrowing their failures.
// An asynchronously completing job reports to its context instead.
func (t *task) handlerFailed(cause Throwable) {
	const message = "Exception in completion handler"
	t.mu.Lock()
	if t.directCompletion {
		if t.handlerFailure == nil {
			t.handlerFailure = NewCompletionHandlerException(message, cause)
		} else {
			t.handlerFailure.AddSuppressed(cause)
		}
		t.mu.Unlock()
		return
	}
	t.mu.Unlock()
	reportTaskFailure(t.job.scope.ctx, NewCompletionHandlerException(message, cause))
}
func (t *task) endDirectCompletion() {
	t.mu.Lock()
	fault := t.handlerFailure
	t.handlerFailure = nil
	t.directCompletion = false
	t.mu.Unlock()
	if fault != nil {
		panic(fault)
	}
}
