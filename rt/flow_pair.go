package rt

import "context"

// Both the transformation and the collector may suspend. Keep the input
// pair alive through the transformation and deliver its result exactly once.
func transformPair[A, B, R any](ctx context.Context, x A, y B, transform func(context.Context, A, B) R, emit func(context.Context, R)) {
	MachineUnit(ctx, func(f *Frame) {
		value := transform(f, x, y)
		f.Then(1, func() {
			emit(f, FrameResult(f, value))
			f.Then(2, f.End)
		})
	})
}

// zip collects the left input in order, and the right input concurrently
// through a rendezvous channel. A separate job lets right completion stop
// only the left collection, including a left source suspended after its
// last emission. An already paired transform keeps the outer context.
func zipFlow[A, B, R any](a Flow[A], b Flow[B], transform func(context.Context, A, B) R) Flow[R] {
	return func(ctx context.Context, emit func(context.Context, R)) {
		CoroutineScopeUnit(ctx, func(c context.Context, scope *Scope) {
			outer := CurrentContext(c)
			right := ProduceChannel(scope, nil, 0, func(step context.Context, p *KotlinProducer[B]) {
				b(step, p.Send)
			})
			left := NewJob(CurrentJob(outer), false)
			stop := newFlowAbort()
			right.InvokeOnClose(func(Throwable) { CancelJob(left, stop) })
			upstream := overlayElements(left.base().scope.ctx, outer, left)
			MachineUnit(c, func(collect *Frame) {
				collect.OnExit(func(*Frame) {
					right.Cancel(nil)
					CancelJob(left, stop)
					if failure := collect.TakeFailure(); failure != nil && failure != stop {
						panic(failure)
					}
				})
				flowSegment(collect, upstream, func(leftContext context.Context) {
					a(leftContext, func(step context.Context, x A) {
						flowSegment(step, outer, func(downstream context.Context) {
							MachineUnit(downstream, func(f *Frame) {
								next := right.ReceiveCatching(f)
								f.Then(1, func() {
									result := FrameResult(f, next)
									if result.IsClosed() {
										if failure := result.ExceptionOrNull(); failure != nil {
											panic(failure)
										}
										panic(stop)
									}
									transformPair(f, x, result.Value(), transform, emit)
									f.Then(2, f.End)
								})
							})
						})
					})
				})
				collect.Then(1, collect.End)
			})
		})
	}
}

// The two-source and vararg variants share batching, completion and
// cancellation rules. A null element counts as a real first value.
func PairFlow[A, B, R any](a Flow[A], b Flow[B], zip bool, transform func(context.Context, A, B) R) Flow[R] {
	if zip {
		return zipFlow(a, b, transform)
	}
	combined := CombineMany([]Flow[any]{WidenFlow[any](a), WidenFlow[any](b)})
	return func(ctx context.Context, emit func(context.Context, R)) {
		combined(ctx, func(c context.Context, items *KArray[any]) {
			transformPair(c, Widen[A](items.Get(0)), Widen[B](items.Get(1)), transform, emit)
		})
	}
}

func PairFlowUnit[A, B any](a Flow[A], b Flow[B], zip bool, transform func(context.Context, A, B)) Flow[struct{}] {
	return PairFlow(a, b, zip, func(ctx context.Context, x A, y B) struct{} { transform(ctx, x, y); return struct{}{} })
}
