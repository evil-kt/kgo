package rt

import "context"

// FlowCatchCause only converts upstream exceptions into a return value.
// A downstream exception, a short-circuit token and collector cancellation
// continue unwinding through the same state machine without invoking catch.
func FlowCatchCause[T any](ctx context.Context, upstream Flow[T], emit func(context.Context, T)) Throwable {
	return Machine[Throwable](ctx, func(f *Frame) {
		var downstream any
		f.OnExit(func(_ *Frame) {
			failure := f.TakeFailure()
			if failure == nil {
				return
			}
			if _, aborted := failure.(*flowAbort); aborted || downstream != nil && SameReference(downstream, failure) {
				panic(failure)
			}
			if f.Context.Err() != nil && isCancellation(ToThrowable(failure)) {
				panic(failure)
			}
			if downstream != nil {
				original := ToThrowable(downstream)
				later := ToThrowable(failure)
				if isCancellation(later) {
					suppressOnce(original, later)
					panic(original)
				}
				suppressOnce(later, original)
				panic(later)
			}
			ReturnValue(f, ToThrowable(failure))
		})
		upstream(f, func(ctx context.Context, v T) {
			MachineUnit(ctx, func(d *Frame) {
				d.OnExit(func(_ *Frame) {
					if err := d.TakeFailure(); err != nil {
						downstream = err
						panic(err)
					}
				})
				emit(d, v)
				d.Then(1, d.End)
			})
		})
		f.Then(1, f.End)
	})
}

// FlowCollectWhile keeps the short-circuit token private to this
// particular traversal. A nested operator cannot consume it. Cancellation
// while unwinding a suspending upstream finally takes precedence over an
// otherwise successful early return.
func FlowCollectWhile[T any](ctx context.Context, upstream Flow[T], predicate func(context.Context, T) bool) {
	MachineUnit(ctx, func(f *Frame) {
		stop := newFlowAbort()
		f.OnExit(func(_ *Frame) {
			if failure := f.TakeFailure(); failure != nil {
				if failure != stop {
					panic(failure)
				}
				ThrowIfCancelled(f.Context)
			}
		})
		upstream(f, func(ctx context.Context, v T) {
			MachineUnit(ctx, func(d *Frame) {
				more := predicate(d, v)
				d.Then(1, func() {
					if !FrameResult(d, more) {
						panic(stop)
					}
				})
			})
		})
		f.Then(1, f.End)
	})
}

func FlowTransformWhile[T, R any](upstream Flow[T], transform func(context.Context, func(context.Context, R), T) bool) Flow[R] {
	return func(ctx context.Context, emit func(context.Context, R)) {
		checked := safeCollector(CurrentContext(ctx), emit)
		FlowCollectWhile(ctx, upstream, func(c context.Context, item T) bool {
			return transform(c, checked, item)
		})
	}
}

// Kotlin's distinctUntilChanged must keep the last emitted key, including a
// genuine null, separately for every collection of a cold flow.
func DistinctFlow[T, K any](upstream Flow[T], key func(T) K, same func(K, K) bool) Flow[T] {
	return func(ctx context.Context, emit func(context.Context, T)) {
		var previous K
		seen := false
		upstream(ctx, func(ctx context.Context, v T) {
			k := key(v)
			if seen && same(previous, k) {
				return
			}
			seen, previous = true, k
			emit(ctx, v)
		})
	}
}
