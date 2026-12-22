package rt

import (
	"context"
	"slices"
	"sync/atomic"
)

type flowChange[T any] struct {
	index int
	value T
}

// CombineMany uses one child per upstream, and a single downstream frame.
// In a batch, apply at most one update per source before a repeated source
// ends the batch. Each emitted array is independent of the live state.
func CombineMany[T any](sources []Flow[T]) Flow[*KArray[T]] {
	inputs := slices.Clone(sources)
	return func(ctx context.Context, emit func(context.Context, *KArray[T])) {
		if len(inputs) == 0 {
			return
		}
		MachineUnit(ctx, func(start *Frame) {
			CoroutineScopeUnit(start, func(c context.Context, scope *Scope) {
				events := NewCoroutineChannel[flowChange[T]](len(inputs), BufferOverflowSuspend, nil)
				children := make([]Job, 0, len(inputs))
				var closing atomic.Bool
				var running atomic.Int64
				running.Store(int64(len(inputs)))
				complete := func(result outcome) {
					// A cancelled input terminates the combined collection.
					// Ignore our own cleanup of siblings after a downstream exit.
					if cause, ok := result.failure.(CancellationException); ok && !closing.Load() && scope.Context().Err() == nil {
						CancelJob(CurrentJob(scope.Context()), cause)
					}
					if running.Add(-1) == 0 {
						events.Close(nil)
					}
				}
				for index, source := range inputs {
					child := scope.Launch(func(parent context.Context, _ *Scope) {
						source(parent, func(sender context.Context, value T) {
							MachineUnit(sender, func(f *Frame) {
								events.Send(f, flowChange[T]{index, value})
								f.Then(1, func() {
									// A fast upstream should not monopolize the event loop.
									Yield(f)
									f.Then(2, f.End)
								})
							})
						})
					})
					children = append(children, child)
					child.base().listen(complete)
				}
				MachineUnit(c, func(f *Frame) {
					f.OnExit(func(_ *Frame) {
						closing.Store(true)
						for _, child := range children {
							child.Cancel()
						}
					})
					latest := make([]T, len(inputs))
					missing := len(inputs)
					// Zero means no value seen. A real null is a value.
					last := make([]uint64, len(inputs))
					var generation uint64
					var next func()
					next = func() {
						ThrowIfCancelled(f.Context)
						read := events.ReceiveCatching(f)
						f.Then(1, func() {
							item := FrameResult(f, read)
							if item.IsClosed() {
								f.End()
								return
							}
							generation++
							for item.IsSuccess() {
								change := item.Value()
								i := change.index
								latest[i] = change.value
								if last[i] == 0 {
									missing--
								}
								if last[i] == generation {
									break
								}
								last[i] = generation
								item = events.TryReceive()
							}
							if missing == 0 {
								emit(f, ReferenceArray(slices.Clone(latest)))
							}
							f.Then(2, next)
						})
					}
					next()
				})
			})
			start.Then(1, start.End)
		})
	}
}
