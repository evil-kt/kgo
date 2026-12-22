// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

import (
	"context"
	"sync"
)

// Job is `kotlinx.coroutines.Job` (ADR-0029, P-28): a launched coroutine. It is an interface so that a `*Deferred[T]` is a Job too, as in Kotlin
// (`joinAll(job, deferred)`, a `List<Job>` of both); `nil` is null.
type Job interface {
	context.Context
	Start() bool
	// Join waits for the coroutine and its children to end; it does not throw the coroutine's failure (the scope does). It throws a CancellationException
	// when ctx, the context of the caller, is cancelled first.
	Join(ctx context.Context)
	// Cancel is `cancel()`: the coroutine and its children are cancelled with a CancellationException; they stop at their next suspension point.
	Cancel()
	// CancelAndJoin is `cancelAndJoin()`.
	CancelAndJoin(ctx context.Context)
	// IsActive is `isActive`: started, not completed and not cancelled.
	IsActive() bool
	// IsCompleted is `isCompleted`: the coroutine and its children have ended, however.
	IsCompleted() bool
	// IsCancelled is `isCancelled`: cancelled or failed (true while its children still unwind), false for a normal completion.
	IsCancelled() bool
	base() *job
}

// job is the state of a launched coroutine; Deferred embeds it.
type job struct {
	scope *Scope
	done  chan struct{}
	// outcome and cancelled are written before done is closed and read after it: no lock (the happens-before of the channel close).
	outcome   Throwable
	cancelled bool
}

func (j *job) base() *job { return j }

// start makes the job of a coroutine launched in s (it is counted as a child of s at once, before its goroutine exists, so a scope cannot end first).
func (j *job) start(s *Scope, async bool) {
	j.scope = newScope(s.ctx, s, async, false)
	j.done = make(chan struct{})
	s.children.Add(1)
}

// run is the goroutine of the coroutine: the body (not started at all when its scope is cancelled already), then the wait for its children, then the
// completion. A failure was reported to the launching scope as it happened (Scope.fail); the launching scope is released last.
func (j *job) run(body func(c *Scope)) {
	c := j.scope
	defer c.parent.children.Done()
	if c.ctx.Err() == nil {
		func() {
			defer func() {
				if r := recover(); r != nil {
					c.bodyPanicked(r)
				}
			}()
			body(c)
		}()
	}
	c.children.Wait()
	j.outcome = c.outcome()
	if j.outcome == nil && c.ctx.Err() != nil {
		j.outcome = cancelledBy(c.ctx)
	}
	j.cancelled = j.outcome != nil
	c.cancel(nil)
	close(j.done)
}

// Launch is `launch { block }` (P-28): block runs on a new goroutine as a child of the scope, which does not end before it has. The Job is its handle.
func (s *Scope) Launch(block func(ctx context.Context, s *Scope)) Job {
	if s.managed() {
		return launchTask(s, nil, block)
	}
	j := &job{}
	j.start(s, false)
	go j.run(func(c *Scope) { block(c.ctx, c) })
	return j
}

// wait blocks until the job is completed, or throws the CancellationException of ctx. When ctx is cancelled because this very coroutine failed (a sibling
// or the parent awaits the child whose failure cancelled the scope), the wait goes on: the coroutine is about to end and its exception is what the caller
// sees, not the cancellation that it caused (the same on every run, whichever of the two the scheduler reports first).
func (j *job) wait(ctx context.Context) {
	select {
	case <-j.done:
		return
	default:
	}
	select {
	case <-j.done:
	case <-ctx.Done():
		if f, ok := context.Cause(ctx).(Throwable); ok && j.scope.failedWith(f) {
			<-j.done
			return
		}
		panic(cancelledBy(ctx))
	}
}

func (j *job) Join(ctx context.Context) {
	j.Start()
	if f, ok := ctx.(*Frame); ok {
		if j.IsCompleted() {
			ThrowIfCancelled(f.Context)
			return
		}
		j.awaitFrame(f, nil)
		return
	}
	j.wait(ctx)
}

func (j *job) Cancel() {
	cause := contextCancellation(j.scope.ctx, "Job was cancelled", nil)
	if j.scope.task != nil {
		j.scope.task.cancel(cause)
		return
	}
	j.scope.cancel(cause)
}

func (j *job) CancelAndJoin(ctx context.Context) {
	j.Cancel()
	j.Join(ctx)
}

func (j *job) IsCompleted() bool {
	select {
	case <-j.done:
		return true
	default:
		return false
	}
}

func (j *job) IsActive() bool {
	return !j.pendingStart() && !j.IsCompleted() && j.scope.ctx.Err() == nil
}

func (j *job) IsCancelled() bool {
	if j.IsCompleted() {
		return j.cancelled
	}
	return j.scope.ctx.Err() != nil
}

// JoinAll is `joinAll(jobs)`: Join of each, in order.
func JoinAll(ctx context.Context, jobs ...Job) {
	if _, ok := ctx.(*Frame); ok && len(jobs) > 0 {
		// The Kotlin implementation joins in order. In particular a later
		// LAZY job must not start before the preceding job finishes.
		MachineUnit(ctx, func(f *Frame) {
			i := 0
			var next func()
			next = func() {
				if i == len(jobs) {
					f.End()
					return
				}
				job := jobs[i]
				i++
				job.Join(f)
				f.Then(1, next)
			}
			next()
		})
		return
	}
	for _, j := range jobs {
		j.Join(ctx)
	}
}

// JoinAllList is `jobs.joinAll()` of a collection.
func JoinAllList(ctx context.Context, jobs []Job) { JoinAll(ctx, jobs...) }

// Deferred is `kotlinx.coroutines.Deferred<T>` (P-28): a Job with a result slot. The value is written before done is closed and read after it (no lock).
type Deferred[T any] struct {
	job
	value T
}

func (d *Deferred[T]) storeResult(value any) { d.value = frameValue[T](value) }

// Async is `async { block }` (P-28): like Launch, with a result that Await gives. Its failure also fails the scope that launched it, except in a supervisor.
func Async[T any](s scoper, block func(ctx context.Context, s *Scope) T) *Deferred[T] {
	if s.scope().managed() {
		return asyncTask(s.scope(), nil, block)
	}
	d := &Deferred[T]{}
	d.start(s.scope(), true)
	go d.run(func(c *Scope) { d.value = block(c.ctx, c) })
	return d
}

// AsyncUnit is Async for a block without a result (`async { println() }`), a Deferred<Unit>.
func AsyncUnit(s scoper, block func(ctx context.Context, s *Scope)) *Deferred[struct{}] {
	return Async(s, func(ctx context.Context, s *Scope) struct{} {
		block(ctx, s)
		return struct{}{}
	})
}

// Await is `await()`: the result, or the exception that the coroutine failed with (the same object) or a CancellationException when it was cancelled;
// a CancellationException too when ctx, the caller's context, is cancelled while it waits.
func (d *Deferred[T]) Await(ctx context.Context) T {
	d.Start()
	if f, ok := ctx.(*Frame); ok {
		if d.IsCompleted() {
			return d.GetCompleted()
		}
		d.awaitFrame(f, func() any { return d.value })
		var zero T
		return zero
	}
	d.wait(ctx)
	if d.outcome != nil {
		panic(d.outcome)
	}
	return d.value
}

// AwaitAll is `awaitAll(deferreds)`: the results in order; the first failure is thrown.
func AwaitAll[T any](ctx context.Context, deferreds ...*Deferred[T]) []T {
	return awaitAll[T](ctx, deferreds)
}

func awaitAll[T any, D DeferredRef[T]](ctx context.Context, deferreds []D) []T {
	out := make([]T, len(deferreds))
	if f, ok := ctx.(*Frame); ok && len(out) > 0 {
		ThrowIfCancelled(ctx)
		w := f.pause(true)
		w.immediate = true
		var mu sync.Mutex
		left := len(deferreds)
		for i, d := range deferreds {
			d.Start()
			w.onDispose(d.base().listen(func(r outcome) {
				if r.failure != nil {
					w.resolve(nil, r.failure)
					return
				}
				mu.Lock()
				out[i] = d.GetCompleted()
				left--
				last := left == 0
				mu.Unlock()
				if last {
					w.resolve(out, nil)
				}
			}))
		}
		return nil
	}
	for i, d := range deferreds {
		out[i] = d.Await(ctx)
	}
	return out
}

// AwaitAllList is `deferreds.awaitAll()` of a collection.
func AwaitAllList[T any](ctx context.Context, deferreds []*Deferred[T]) []T {
	return AwaitAll(ctx, deferreds...)
}
