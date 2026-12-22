package rt

import "context"

func FlowLast[T any](ctx context.Context, source Flow[T]) T {
	return flowTerminal(ctx, source, false)
}
func FlowSingle[T any](ctx context.Context, source Flow[T]) T {
	return flowTerminal(ctx, source, true)
}
func flowTerminal[T any](ctx context.Context, source Flow[T], single bool) T {
	return Machine[T](ctx, func(f *Frame) {
		var value T
		var seen bool
		source(f, func(_ context.Context, v T) {
			// The second emit fails immediately. onCompletion and finally
			// must observe that exception at the original emission.
			if single && seen {
				panic(NewIllegalArgumentException(Ptr("Flow has more than one element"), nil))
			}
			seen = true
			value = v
		})
		f.Then(1, func() {
			if !seen {
				panic(NewNoSuchElementException(Ptr("Expected at least one element"), nil))
			}
			ReturnValue(f, value)
		})
	})
}

// The sentinel is a separate flag. A null value may be the first element,
// an intermediate result or the final result.
func collectReduced[S, T any](ctx context.Context, source Flow[T], op func(context.Context, S, T) S, emit func(context.Context, S), end func(S, bool)) {
	MachineUnit(ctx, func(f *Frame) {
		var value S
		seen := false
		source(f, func(ctx context.Context, v T) {
			MachineUnit(ctx, func(d *Frame) {
				publish := func(next S) {
					value = next
					if emit != nil {
						emit(d, value)
						d.Then(2, d.End)
					}
				}
				if !seen {
					seen = true
					publish(Widen[S](Erase(v)))
					return
				}
				r := op(d, value, v)
				d.Then(1, func() { publish(FrameResult(d, r)) })
			})
		})
		f.Then(1, func() { end(value, seen) })
	})
}

func FlowReduce[S, T any](ctx context.Context, source Flow[T], op func(context.Context, S, T) S) S {
	return Machine[S](ctx, func(f *Frame) {
		var result S
		collectReduced(f, source, op, nil, func(v S, seen bool) {
			if !seen {
				panic(NewNoSuchElementException(Ptr("Empty flow can't be reduced"), nil))
			}
			result = v
		})
		f.Then(1, func() { ReturnValue(f, result) })
	})
}
func FlowRunningReduce[T any](source Flow[T], op func(context.Context, T, T) T) Flow[T] {
	return func(ctx context.Context, emit func(context.Context, T)) {
		collectReduced(ctx, source, op, emit, func(T, bool) {})
	}
}

func FlowReduceUnit[T any](ctx context.Context, source Flow[T], op func(context.Context, struct{}, T)) struct{} {
	return FlowReduce(ctx, source, func(c context.Context, a struct{}, v T) struct{} { op(c, a, v); return struct{}{} })
}
func FlowRunningReduceUnit(source Flow[struct{}], op func(context.Context, struct{}, struct{})) Flow[struct{}] {
	return FlowRunningReduce(source, func(c context.Context, a, b struct{}) struct{} { op(c, a, b); return struct{}{} })
}
