// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

import (
	"context"
	"fmt"
	"math"
	"runtime"
	"time"
)

// Cancellation is cooperative (ADR-0029 section 4): every blocking primitive of rt looks at `ctx.Done()` and panics with a CancellationException. Go cannot
// interrupt a CPU loop, which has to poll `isActive` (Scope.IsActive, IsActive) or call EnsureActive.

// Delay is `delay(timeMillis)`: it suspends the coroutine for ms milliseconds, or throws a CancellationException as soon as ctx is cancelled. The timer is
// stopped on every way out, so nothing is left behind. A delay of 0 or less only checks the cancellation.
func Delay(ctx context.Context, ms int64) {
	if _, ok := ctx.(*Frame); ok && ms <= 0 {
		return
	}
	ThrowIfCancelled(ctx)
	if ms <= 0 {
		return
	}
	if f, ok := ctx.(*Frame); ok {
		if scheduler, ok := clockDelegate(elementsOf(f.Context)[DispatcherKey]).(DelayProvider); ok && ms != math.MaxInt64 {
			SuspendCancellable(f, func(c *CancellableContinuation[struct{}]) {
				scheduler.ScheduleResumeAfterDelay(ms, c)
			})
			return
		}
		w := f.pause(true)
		w.unit = true
		if ms == math.MaxInt64 {
			return
		}
		timer := time.AfterFunc(millis(ms), func() { w.resolve(nil, nil) })
		w.onDispose(func() { timer.Stop() })
		return
	}
	timer := time.NewTimer(millis(ms))
	defer timer.Stop()
	select {
	case <-timer.C:
	case <-ctx.Done():
		panic(cancelledBy(ctx))
	}
}

// Yield is `yield()`: a suspension point that lets the other goroutines run and throws when ctx is cancelled.
func Yield(ctx context.Context) {
	ThrowIfCancelled(ctx)
	if f, ok := ctx.(*Frame); ok {
		w := f.pause(true)
		w.unit = true
		w.yield = true
		w.resolve(nil, nil)
		return
	}
	runtime.Gosched()
}

// EnsureActive is `ensureActive()`: it throws the CancellationException of ctx when the coroutine is cancelled.
func EnsureActive(ctx context.Context) { ThrowIfCancelled(ctx) }

// IsActive is `isActive` of a coroutine context: false when it is cancelled.
func IsActive(ctx context.Context) bool { return ctx.Err() == nil }

// IsActive is `isActive` of a scope: false when its coroutine is cancelled (by `cancel()`, a failure, a timeout or its parent).
func (s *Scope) IsActive() bool {
	if s.owner != nil || s.standalone {
		j := s.contextJob()
		return j == nil || j.IsActive()
	}
	return s.ctx.Err() == nil
}

// EnsureActive is `ensureActive()` of a scope.
func (s *Scope) EnsureActive() {
	if s.owner != nil || s.standalone {
		if j := s.contextJob(); j != nil {
			EnsureJobActive(j)
		}
		return
	}
	ThrowIfCancelled(s.ctx)
}

// timeoutMessage is the message of the TimeoutCancellationException of Kotlin.
func timeoutMessage(ms int64) *string {
	if ms <= 0 {
		return Ptr("Timed out immediately")
	}
	m := fmt.Sprintf("Timed out waiting for %d ms", ms)
	return &m
}

// The name belongs to the scope which started the timeout. A child
// can install another name before the timer fires.
func timeoutFor(ctx context.Context, ms int64) *string {
	if ms > 0 {
		if name := ContextGet[*CoroutineName](ctx, NameKey); name != nil {
			return Ptr(fmt.Sprintf("Coroutine \"%s\" timed out waiting for %d ms", name.Name, ms))
		}
	}
	return timeoutMessage(ms)
}

// runTimed runs block in a scope that is cancelled after ms milliseconds. It returns the result and a nil exception when the block ended, or the zero
// result and the TimeoutCancellationException when the deadline cancelled it. The exception is made here, in the frame of the `withTimeout` call, and is the
// cause of the cancellation: the suspension points of the block that the deadline interrupts throw that very object, so a nested `withTimeout` of an outer
// deadline passes it on and the outer one recognises it, while a timeout of the inner scope never cancels the outer one. Any other exception of the block goes on.
func runTimed[T any](parent context.Context, ms int64, block func(ctx context.Context, s *Scope) T) (T, TimeoutCancellationException) {
	timeout := NewTimeoutCancellationException(timeoutFor(parent, ms), nil)
	var zero T
	if ms <= 0 {
		return zero, timeout
	}
	tctx, cancel := context.WithCancelCause(parent)
	defer cancel(nil)
	timer := time.AfterFunc(millis(ms), func() { cancel(timeout) })
	defer timer.Stop()
	var result T
	var failure Throwable
	func() {
		defer func() {
			if r := recover(); r != nil {
				failure = ToThrowable(r)
			}
		}()
		result = runScope(tctx, false, block)
	}()
	if failure == nil {
		return result, nil
	}
	if _, ok := failure.(CancellationException); ok && context.Cause(tctx) == error(timeout) && parent.Err() == nil {
		return zero, timeout
	}
	panic(failure)
}

// WithTimeout is `withTimeout(timeMillis) { block }`: like CoroutineScope, but throws a TimeoutCancellationException when the block has not ended after ms
// milliseconds (its suspension points throw, it has to reach one: the cancellation is cooperative).
func WithTimeout[T any](ctx context.Context, ms int64, block func(ctx context.Context, s *Scope) T) T {
	if f, ok := ctx.(*Frame); ok {
		startTimed(f, ms, block, false)
		var zero T
		return zero
	}
	result, timeout := runTimed(ctx, ms, block)
	if timeout != nil {
		panic(timeout)
	}
	return result
}

// WithTimeoutUnit is WithTimeout for a block without a result.
func WithTimeoutUnit(ctx context.Context, ms int64, block func(ctx context.Context, s *Scope)) {
	WithTimeout(ctx, ms, func(ctx context.Context, s *Scope) struct{} {
		block(ctx, s)
		return struct{}{}
	})
}

// WithTimeoutPair is the core of `withTimeoutOrNull`: the result and true, or the zero value and false when the deadline came first.
func WithTimeoutPair[T any](ctx context.Context, ms int64, block func(ctx context.Context, s *Scope) T) *Pair[T, bool] {
	if f, ok := ctx.(*Frame); ok {
		startTimed(f, ms, block, true)
		return nil
	}
	result, timeout := runTimed(ctx, ms, block)
	return &Pair[T, bool]{First: result, Second: timeout == nil}
}

// WithTimeoutPairUnit is WithTimeoutPair for a block without a result.
func WithTimeoutPairUnit(ctx context.Context, ms int64, block func(ctx context.Context, s *Scope)) *Pair[struct{}, bool] {
	return WithTimeoutPair(ctx, ms, func(ctx context.Context, s *Scope) struct{} {
		block(ctx, s)
		return struct{}{}
	})
}

// Standard context elements select the scheduler for a Kotlin frame.
// NonCancellable replaces the inherited cancellation relationship.
type markerContext struct {
	context.Context
	name string
}

func (m *markerContext) String() string { return m.name }

// The values of `Dispatchers.Default`, `Dispatchers.IO`, `Dispatchers.Unconfined` and `NonCancellable`.
var (
	DispatchersDefault    context.Context = &markerContext{context.Background(), "Dispatchers.Default"}
	DispatchersIO         context.Context = &markerContext{context.Background(), "Dispatchers.IO"}
	DispatchersUnconfined context.Context = &markerContext{context.Background(), "Dispatchers.Unconfined"}
)

// WithContext waits for the block and its children. Changing dispatchers
// requires dispatch in both directions, including a cancellation check on
// return. NonCancellable permits suspending cleanup after cancellation.
func WithContext[T any](ctx context.Context, with context.Context, block func(ctx context.Context, s *Scope) T) T {
	if f, ok := ctx.(*Frame); ok {
		base := f.Context
		detached := elementsOf(with)[JobKey] == NonCancellable
		if detached {
			base = context.WithoutCancel(base)
		} else if replacement := ContextGet[Job](with, JobKey); replacement != nil {
			base = overlayElements(replacement.base().scope.ctx, base, replacement)
		}
		base = composeElements(base, with, nil, switchContext)
		ThrowIfCancelled(base)
		d := dispatchFor(with, f.dispatcher)
		nestedScope(f, base, d, false, block, func(r outcome) outcome {
			if !sameDispatcher(d, f.dispatcher) && r.failure == nil && f.Context.Err() != nil {
				r.failure = cancelledBy(f.Context)
			}
			return r
		})
		var zero T
		return zero
	}
	if with == NonCancellable {
		ctx = context.WithoutCancel(ctx)
	}
	return runScope(ctx, false, block)
}

// WithContextUnit is WithContext for a block without a result.
func WithContextUnit(ctx context.Context, with context.Context, block func(ctx context.Context, s *Scope)) {
	WithContext(ctx, with, func(ctx context.Context, s *Scope) struct{} {
		block(ctx, s)
		return struct{}{}
	})
}

// CurrentContext is `currentCoroutineContext()`: the context of the calling coroutine, the `ctx` of the suspend function that calls it.
func CurrentContext(ctx context.Context) context.Context {
	if frame, ok := ctx.(*Frame); ok {
		return frame.Context
	}
	return ctx
}

func millis(ms int64) time.Duration {
	const maxTime = time.Duration(1<<63 - 1)
	if ms > int64(maxTime/time.Millisecond) {
		return maxTime
	}
	return time.Duration(ms) * time.Millisecond
}

func startTimed[T any](f *Frame, ms int64, body func(context.Context, *Scope) T, nullable bool) {
	timeout := NewTimeoutCancellationException(timeoutFor(f.Context, ms), nil)
	if ms <= 0 {
		if !nullable {
			panic(timeout)
		}
		w := f.pause(false)
		w.immediate = true
		w.resolve(&Pair[T, bool]{}, nil)
		return
	}
	ctx, cancel := context.WithCancelCause(f.Context)
	timer := scheduleTimeout(f.Context, ms, func() { cancel(timeout) })
	nestedScope(f, ctx, f.dispatcher, false, body, func(r outcome) outcome {
		timer.Dispose()
		mine := context.Cause(ctx) == timeout
		cancel(nil)
		if nullable {
			if _, cancelled := r.failure.(CancellationException); cancelled && mine && f.Context.Err() == nil {
				return outcome{value: &Pair[T, bool]{}}
			}
			if r.failure == nil {
				r.value = &Pair[T, bool]{First: frameValue[T](r.value), Second: true}
			}
		}
		return r
	})
}
