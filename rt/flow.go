// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

import (
	"context"
	"strconv"
)

// Flow is `kotlinx.coroutines.flow.Flow<T>` (ADR-0029 section 9, P-33): a cold stream, the function that runs the flow's body with the collector's `emit`.
// Like ADR-0023's iter.Seq it is push style, but `emit` is a suspend function, so both get the context. Nothing runs before the function is called, and
// every call runs the body again (cold). A `FlowCollector<T>` is the `emit` function itself, `func(context.Context, T)`.
type Flow[T any] func(ctx context.Context, emit func(context.Context, T))

// NewFlow is `flow { block }`: the block's `this` is the collector's emit, which also checks that the collecting coroutine is still active, so that a flow
// that never suspends (`while (true) emit(i++)`) ends with the cancellation of the collector.
func NewFlow[T any](block func(ctx context.Context, emit func(context.Context, T))) Flow[T] {
	return func(ctx context.Context, emit func(context.Context, T)) {
		if f, ok := ctx.(*Frame); ok {
			block(ctx, safeCollector(f.Context, emit))
			return
		}
		block(ctx, func(ctx context.Context, v T) {
			ThrowIfCancelled(ctx)
			emit(ctx, v)
		})
	}
}

// recoverAbort is deferred by the collector that panics with token: it swallows that panic and passes on any other.
func recoverAbort(token *flowAbort) {
	if r := recover(); r != nil {
		if a, ok := r.(*flowAbort); ok && a == token {
			return
		}
		panic(r)
	}
}

// FlowTake is `take(count)`: the first count elements; the upstream is stopped (its `finally` blocks run) after the last one, which is not asked for more.
func FlowTake[T any](upstream Flow[T], count int) Flow[T] {
	if count <= 0 {
		panic(NewIllegalArgumentException(Ptr("Requested element count "+strconv.Itoa(count)+" should be positive"), nil))
	}
	return func(ctx context.Context, emit func(context.Context, T)) {
		if _, ok := ctx.(*Frame); ok {
			MachineUnit(ctx, func(f *Frame) {
				token := newFlowAbort()
				taken := 0
				f.OnExit(func(_ *Frame) {
					if r := f.TakeFailure(); r != nil && r != token {
						panic(r)
					}
				})
				upstream(f, func(c context.Context, v T) {
					MachineUnit(c, func(inner *Frame) {
						if taken >= count {
							panic(token)
						}
						taken++
						emit(inner, v)
						inner.Then(1, func() {
							if taken >= count {
								panic(token)
							}
						})
					})
				})
				f.Then(1, f.End)
			})
			return
		}
		token := newFlowAbort()
		taken := 0
		defer recoverAbort(token)
		upstream(ctx, func(ctx context.Context, v T) {
			// a collector that went on after the limit (a `catch` that swallowed the stop) is stopped again
			if taken >= count {
				panic(token)
			}
			taken++
			emit(ctx, v)
			if taken >= count {
				panic(token)
			}
		})
	}
}

// FlowDrop is `drop(count)`: all values but the first count (each collection counts again, the flow is cold).
func FlowDrop[T any](upstream Flow[T], count int) Flow[T] {
	if count < 0 {
		panic(NewIllegalArgumentException(Ptr("Drop count should be non-negative, but had "+strconv.Itoa(count)), nil))
	}
	return func(ctx context.Context, emit func(context.Context, T)) {
		skipped := 0
		upstream(ctx, func(ctx context.Context, v T) {
			if skipped >= count {
				emit(ctx, v)
			} else {
				skipped++
			}
		})
	}
}

// FlowFirst is `first()`: the first element, the upstream stopped after it; an empty flow throws NoSuchElementException.
func FlowFirst[T any](ctx context.Context, f Flow[T]) T {
	var result T
	found := false
	token := newFlowAbort()
	accept := func(_ context.Context, v T) {
		result, found = v, true
		panic(token)
	}
	value := func() T {
		if !found {
			panic(NewNoSuchElementException(Ptr("Expected at least one element"), nil))
		}
		return result
	}
	if _, ok := ctx.(*Frame); ok {
		return Machine[T](ctx, func(frame *Frame) {
			frame.OnExit(func(_ *Frame) {
				if r := frame.TakeFailure(); r == token {
					// Upstream finally blocks can suspend and consume a
					// cancellation exception while their job stays cancelled.
					ThrowIfCancelled(frame.Context)
					ReturnValue(frame, result)
				} else if r != nil {
					panic(r)
				}
			})
			f(frame, accept)
			// An upstream may have caught the short-circuit exception.
			frame.Then(1, func() { ReturnValue(frame, value()) })
		})
	}
	func() {
		defer func() {
			if failure := recover(); failure != nil {
				if failure != token {
					panic(failure)
				}
				ThrowIfCancelled(ctx)
			}
		}()
		f(ctx, accept)
	}()
	return value()
}

// FlowCollect is `collect()` without a collector: the flow runs for its effects.
func FlowCollect[T any](ctx context.Context, f Flow[T]) {
	f(ctx, func(context.Context, T) {})
}
