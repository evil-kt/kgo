package rt

import (
	"context"
	"math/rand/v2"
	"sync/atomic"
)

// Every clause of one selection competes for the same continuation.
// Registration and reservation never enter a user's suspending block.
// Selection requires no goroutines and allocates no workers for losers.
type selectRegistration struct {
	source   any
	register func(context.Context, *suspension)
}

type SelectBuilder[R any] struct {
	entries []selectRegistration
	sealed  bool
}

type SelectClause0 struct {
	source   any
	register func(context.Context, *suspension, func() outcome)
}
type SelectClause1[Q any] struct {
	source   any
	register func(context.Context, *suspension, func(Q) outcome)
}
type SelectClause2[P, Q any] struct {
	source   any
	register func(context.Context, *suspension, P, func(Q) outcome)
}

type selectedAction[R any] func(context.Context) R

var selectOrder atomic.Uint64

func (b *SelectBuilder[R]) add(source any, register func(context.Context, *suspension)) {
	if b.sealed {
		panic(NewIllegalStateException(Ptr("Select builder has already returned"), nil))
	}
	b.entries = append(b.entries, selectRegistration{source, register})
}

func Select[R any](ctx context.Context, unbiased bool, build func(*SelectBuilder[R])) R {
	return Machine[R](ctx, func(f *Frame) {
		b := new(SelectBuilder[R])
		build(b)
		b.sealed = true
		if unbiased {
			rand.Shuffle(len(b.entries), func(i, j int) { b.entries[i], b.entries[j] = b.entries[j], b.entries[i] })
		}
		w := f.pause(true)
		w.immediate = true
		w.selection = selectOrder.Add(1)
		// A registration error must retire the clauses already installed.
		defer func() {
			if err := recover(); err != nil {
				w.resolve(nil, err)
				panic(err)
			}
		}()
		seen := make(map[any]bool, len(b.entries))
		for _, slot := range b.entries {
			w.mu.Lock()
			chosen := w.ready
			w.mu.Unlock()
			if chosen {
				break
			}
			if slot.source != nil {
				if seen[slot.source] {
					panic(NewIllegalStateException(Ptr("Cannot use select clauses on the same object"), nil))
				}
				seen[slot.source] = true
			}
			slot.register(f.Context, w)
		}
		b.entries = nil
		f.Then(1, func() {
			action := frameValue[selectedAction[R]](f.reply.value)
			value := action(f)
			f.Then(2, func() { ReturnValue(f, FrameResult(f, value)) })
		})
	})
}

// A Kotlin suspend lambda returning Unit has no Go result parameter.
// Retain the typed result for every other lambda, including nullable values.
func choice0[R any](block any) outcome {
	return outcome{value: selectedAction[R](func(ctx context.Context) R {
		if fn, ok := block.(func(context.Context)); ok {
			fn(ctx)
			var zero R
			return zero
		}
		return block.(func(context.Context) R)(ctx)
	})}
}
func choice1[R, Q any](block any, value Q) outcome {
	return outcome{value: selectedAction[R](func(ctx context.Context) R {
		if fn, ok := block.(func(context.Context, Q)); ok {
			fn(ctx, value)
			var zero R
			return zero
		}
		return block.(func(context.Context, Q) R)(ctx, value)
	})}
}
func SelectRegister0[R any](b *SelectBuilder[R], clause *SelectClause0, block any) {
	b.add(clause.source, func(ctx context.Context, w *suspension) {
		clause.register(ctx, w, func() outcome { return choice0[R](block) })
	})
}
func SelectRegister1[R, Q any](b *SelectBuilder[R], clause *SelectClause1[Q], block any) {
	b.add(clause.source, func(ctx context.Context, w *suspension) {
		clause.register(ctx, w, func(q Q) outcome { return choice1[R](block, q) })
	})
}
func SelectRegister2[R, P, Q any](b *SelectBuilder[R], clause *SelectClause2[P, Q], param P, block any) {
	b.add(clause.source, func(ctx context.Context, w *suspension) {
		clause.register(ctx, w, param, func(q Q) outcome { return choice1[R](block, q) })
	})
}
func SelectTimeout[R any](b *SelectBuilder[R], ms int64, block any) {
	b.add(nil, func(ctx context.Context, w *suspension) {
		complete := func() { w.complete(choice0[R](block), nil) }
		if ms <= 0 {
			complete()
			return
		}
		timer := scheduleTimeout(ctx, ms, complete)
		w.onDispose(timer.Dispose)
	})
}

func OnJoin(j Job) *SelectClause0 {
	if j == NonCancellable {
		cannotJoinNonCancellable()
	}
	return &SelectClause0{j.base(), func(_ context.Context, w *suspension, ready func() outcome) {
		j.Start()
		w.onDispose(j.base().listen(func(outcome) { w.complete(ready(), nil) }))
	}}
}
func OnAwait[T any](d DeferredRef[T]) *SelectClause1[T] {
	return &SelectClause1[T]{d.base(), func(_ context.Context, w *suspension, ready func(T) outcome) {
		d.Start()
		w.onDispose(d.base().listen(func(r outcome) {
			if r.failure != nil {
				w.resolve(nil, r.failure)
				return
			}
			w.complete(ready(d.GetCompleted()), nil)
		}))
	}}
}
