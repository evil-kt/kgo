package rt

import (
	"context"
	"sync/atomic"
)

// Scopes that run sequentially on the collector's behalf (for example a
// coroutineScope or withTimeout block) may emit. Launched children may not.
// Identity of every element other than Job must also be preserved.
func flowContextMatches(collect, emit context.Context) bool {
	if collect == emit {
		return true
	}
	expected, actual := elementsOf(collect), elementsOf(emit)
	// A collector started with EmptyCoroutineContext has no Job at all.
	// A sequential scoped child may temporarily add exactly that element.
	want, got := expected[JobKey], actual[JobKey]
	for got != nil && got != want {
		j, ok := got.(Job)
		if !ok || j.base().scope.task == nil || !j.base().scope.task.scoped {
			return false
		}
		got = JobParent(j)
	}
	if got != want {
		return false
	}
	for key, value := range expected {
		if key != JobKey && actual[key] != value {
			return false
		}
	}
	for key := range actual {
		if _, ok := expected[key]; key != JobKey && !ok {
			return false
		}
	}
	return true
}

func safeCollector[T any](collect context.Context, emit func(context.Context, T)) func(context.Context, T) {
	var failed, busy atomic.Bool
	return func(ctx context.Context, value T) {
		MachineUnit(ctx, func(f *Frame) {
			ThrowIfCancelled(f.Context)
			if failed.Load() {
				panic(NewIllegalStateException(Ptr("Flow exception transparency is violated: a previous emit failed"), nil))
			}
			if !flowContextMatches(collect, f.Context) {
				failed.Store(true)
				panic(NewIllegalStateException(Ptr("Flow invariant is violated: emission happened in a different context. Use flowOn or channelFlow"), nil))
			}
			if !busy.CompareAndSwap(false, true) {
				failed.Store(true)
				panic(NewIllegalStateException(Ptr("Flow invariant is violated: concurrent emission. Use channelFlow"), nil))
			}
			f.OnExit(func(_ *Frame) {
				if f.result.failure != nil {
					failed.Store(true)
				}
				busy.Store(false)
			})
			emit(f, value)
			f.Then(1, f.End)
		})
	}
}

func CallbackFlow[T any](block func(context.Context, *KotlinProducer[T])) Flow[T] {
	return ChannelFlow(nil, ChannelBuffered, BufferOverflowSuspend, checkCallbackClose(block))
}

func checkCallbackClose[T any](block func(context.Context, *KotlinProducer[T])) func(context.Context, *KotlinProducer[T]) {
	return func(ctx context.Context, p *KotlinProducer[T]) {
		MachineUnit(ctx, func(f *Frame) {
			block(f, p)
			f.Then(1, func() {
				if !p.IsClosedForSend() {
					panic(NewIllegalStateException(Ptr("callbackFlow block returned with an open channel. Use awaitClose { ... } to unregister the callback"), nil))
				}
			})
		})
	}
}

// A failing upstream forbids emission from onCompletion, even when the
// upstream exception was not caused by a downstream emit.
func FlowCompletionFailure[T any](ctx context.Context, _ Flow[T], cause Throwable, action func(context.Context, func(context.Context, T), Throwable)) {
	action(ctx, func(context.Context, T) { panic(cause) }, cause)
}
