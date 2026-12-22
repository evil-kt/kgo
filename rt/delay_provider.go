package rt

import (
	"context"
	"math"
	"time"
)

// A Kotlin dispatcher can own both suspension and timeout scheduling.
// Timers and select clauses return an idempotent disposal action so that a
// lost reservation cannot retain its coroutine or an outstanding timer.
type DelayProvider interface {
	ScheduleResumeAfterDelay(int64, *CancellableContinuation[struct{}])
}
type timeoutProvider interface {
	InvokeOnTimeout(int64, Runnable, context.Context) Disposable
}

// Limited views keep their own queue, but delays and timeouts belong
// to the original clock. Save the delegate once, including across nested
// limits, without retaining an unrelated job or propagation context.
type clockDelegateKey struct{}

func clockDelegate(dispatcher any) any {
	if marker, ok := dispatcher.(*markerContext); ok {
		if owner := marker.Value(clockDelegateKey{}); owner != nil {
			return owner
		}
	}
	return dispatcher
}

func DefaultTimeout(ms int64, task Runnable) Disposable {
	timer := time.AfterFunc(millis(ms), task.Run)
	return NewDisposable(func() { timer.Stop() })
}
func DispatchTimeout(provider any, ms int64, task Runnable, ctx context.Context) Disposable {
	if timeout, ok := clockDelegate(provider).(timeoutProvider); ok {
		return timeout.InvokeOnTimeout(ms, task, ctx)
	}
	return DefaultTimeout(ms, task)
}
func scheduleTimeout(ctx context.Context, ms int64, run func()) Disposable {
	return DispatchTimeout(elementsOf(ctx)[DispatcherKey], ms, RunnableFunc(run), ctx)
}

// A runBlocking or Unconfined queue belongs to the executing continuation.
// It remains the same queue after resumption on another Go worker.
type CoroutineEventLoop struct{ queue *runnableQueue }

func CurrentEventLoop(ctx context.Context) *CoroutineEventLoop {
	switch d := contextDispatcher(ctx, nil).(type) {
	case *eventLoop:
		return &CoroutineEventLoop{&d.runnableQueue}
	case *unconfinedDispatcher:
		return &CoroutineEventLoop{&d.runnableQueue}
	case *userDispatcher:
		return &CoroutineEventLoop{&inlineLoop(d).runnableQueue}
	default:
		return nil
	}
}
func (loop *CoroutineEventLoop) ProcessNextEvent() int64 {
	q := loop.queue
	q.mu.Lock()
	next := q.pop()
	q.mu.Unlock()
	if next == nil {
		return math.MaxInt64
	}
	next()
	return 0
}
