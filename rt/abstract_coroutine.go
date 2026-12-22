package rt

import "context"

// AbstractCoroutine is a single object viewed as a context element, a
// scope, or its own continuation. A Kotlin subclass embeds CoroutineBase.
type AbstractCoroutine[T any] interface {
	Job
	Continuation[T]
	CoroutineContext() context.Context
	CancelCoroutine(Throwable) bool
}

type CoroutineBase[T any] struct{ Job }

func (b *CoroutineBase[T]) Context() context.Context          { return b.base().scope.ctx }
func (b *CoroutineBase[T]) CoroutineContext() context.Context { return b.Context() }

// Attach installs the embedded Job before publishing the child through its
// parent. Completion of the continuation still waits for child cleanups.
// Register lifecycle notifications before externally visible observers.
func AttachCoroutine[T any](slot **CoroutineBase[T], self Job, ctx context.Context, attach, active bool,
	onStart func(), onCancelling func(Throwable), onCompleted func(T), onCancelled func(Throwable, bool)) {
	base := &CoroutineBase[T]{Job: &job{}}
	*slot = base
	var parent *task
	if j := ContextGet[Job](ctx, JobKey); attach && j != nil && j != NonCancellable {
		parent = j.base().scope.task
	} else {
		ctx = context.WithoutCancel(ctx)
	}
	t := newTask(parent, ctx, contextDispatcher(ctx, defaultPool), self, false, false, nil)
	handled := !t.reportUnhandled
	t.reportUnhandled = false
	if onCancelling != nil {
		OnJobCompletionAt(self, true, true, onCancelling)
	}
	if onCompleted != nil || onCancelled != nil {
		OnJobCompletion(self, func(failure Throwable) {
			if failure != nil {
				if onCancelled != nil {
					onCancelled(failure, handled || isCancellation(failure))
				}
			} else if onCompleted != nil {
				onCompleted(frameValue[T](t.result))
			}
		})
	}
	if !active {
		t.setLazy(func() {
			if onStart != nil {
				onStart()
			}
		})
	}
}

func (b *CoroutineBase[T]) CancelCoroutine(cause Throwable) bool {
	t := b.base().scope.task
	t.mu.Lock()
	done := t.complete || t.failure != nil || t.cancellation != nil
	t.mu.Unlock()
	if done {
		return false
	}
	if cause == nil {
		cause = contextCancellation(b.Context(), "Coroutine was cancelled", nil)
	}
	t.fail(cause)
	return true
}

func claimCoroutine(t *task) {
	t.mu.Lock()
	if t.complete || t.claimed || t.bodyDone {
		t.mu.Unlock()
		resumeTwice()
	}
	t.claimed = true
	stop := t.stopStart
	t.lazy, t.stopStart = nil, nil
	t.mu.Unlock()
	if stop != nil {
		stop()
	}
}
func (b *CoroutineBase[T]) ResumeWith(result *Result[T]) {
	t := b.base().scope.task
	claimCoroutine(t)
	t.bodyEnded(outcome{result.value, result.err})
}
func StartAbstract[T, R any](self AbstractCoroutine[T], mode CoroutineStart, receiver R, block func(context.Context, R) T) {
	t := self.base().scope.task
	claimCoroutine(t)
	startTask(t, func(ctx context.Context, _ *Scope) T { return block(ctx, receiver) }, mode)
}
func StartAbstractUnit[R any](self AbstractCoroutine[struct{}], mode CoroutineStart, receiver R, block func(context.Context, R)) {
	StartAbstract(self, mode, receiver, func(ctx context.Context, r R) struct{} { block(ctx, r); return struct{}{} })
}
