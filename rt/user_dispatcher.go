package rt

import (
	"context"
	"sync"
)

// Runnable is the Kotlin task passed to CoroutineDispatcher.dispatch.
type Runnable interface{ Run() }
type RunnableFunc func()

func (fn RunnableFunc) Run() { fn() }

type dispatchElement interface {
	context.Context
	Dispatch(context.Context, Runnable)
}
type yieldElement interface {
	DispatchYield(context.Context, Runnable)
}
type dispatchPolicy interface{ IsDispatchNeeded(context.Context) bool }

type userDispatcher struct {
	element dispatchElement
	ctx     context.Context
	inline  *unconfinedDispatcher
}

// A dispatcher with isDispatchNeeded=false still participates in the
// caller's unconfined event loop. Reentrant resumptions go to its FIFO
// instead of entering a second Kotlin call stack.
func inlineLoop(d dispatcher) *unconfinedDispatcher {
	switch current := d.(type) {
	case *unconfinedDispatcher:
		return current
	case *userDispatcher:
		if main, ok := current.element.(*mainDispatcher); ok {
			return &main.inline
		}
		return current.inline
	}
	return nil
}

func (d *userDispatcher) dispatch(task func()) {
	if policy, ok := d.element.(dispatchPolicy); ok && !policy.IsDispatchNeeded(d.ctx) {
		inlineLoop(d).dispatch(task)
		return
	}
	d.element.Dispatch(d.ctx, RunnableFunc(task))
}
func (d *userDispatcher) dispatchYield(task func()) {
	if custom, ok := d.element.(yieldElement); ok {
		custom.DispatchYield(d.ctx, RunnableFunc(task))
		return
	}
	d.element.Dispatch(d.ctx, RunnableFunc(task))
}

func bindDispatcher(d dispatcher, ctx context.Context) dispatcher {
	if custom, ok := d.(*userDispatcher); ok {
		return &userDispatcher{custom.element, ctx, custom.inline}
	}
	return d
}
func sameDispatcher(a, b dispatcher) bool {
	if a == b {
		return true
	}
	x, xok := a.(*userDispatcher)
	y, yok := b.(*userDispatcher)
	return xok && yok && SameReference(x.element, y.element)
}

func DispatchOn(element, ctx context.Context, task Runnable) {
	if element == DispatchersUnconfined {
		if loop := inlineLoop(contextDispatcher(ctx, nil)); loop != nil {
			loop.dispatch(task.Run)
			return
		}
	}
	if custom, ok := element.(dispatchElement); ok {
		custom.Dispatch(ctx, task)
		return
	}
	target := dispatchFor(element, defaultPool)
	if limited, ok := target.(*limitedDispatcher); ok {
		limited.submit(task.Run, func(cause Throwable) { panic(NewDispatchException(cause, element, ctx)) })
		return
	}
	target.dispatch(task.Run)
}
func DispatchYieldOn(element, ctx context.Context, task Runnable) {
	if custom, ok := element.(yieldElement); ok {
		custom.DispatchYield(ctx, task)
		return
	}
	DispatchOn(element, ctx, task)
}
func IsDispatchNeeded(element, ctx context.Context) bool {
	if policy, ok := element.(dispatchPolicy); ok {
		return policy.IsDispatchNeeded(ctx)
	}
	return element != DispatchersUnconfined
}

func InterceptContinuation[T any](element context.Context, c Continuation[T]) Continuation[T] {
	if interceptor, ok := element.(continuationInterceptor); ok {
		return customIntercept(interceptor, c)
	}
	d := bindDispatcher(dispatchFor(element, &unconfinedDispatcher{}), c.Context())
	if _, ok := d.(*unconfinedDispatcher); ok {
		return c
	}
	return NewContinuation(c.Context(), func(r *Result[T]) { d.dispatch(func() { c.ResumeWith(r) }) })
}

// A limited view uses its backing dispatcher. Idle lanes release workers,
// and a suspended continuation gives up its lane immediately.
type laneWork struct {
	run    func()
	reject func(Throwable)
}

type limitedDispatcher struct {
	mu             sync.Mutex
	ready          []laneWork
	base           dispatcher
	limit, running int
}

func (d *limitedDispatcher) dispatch(task func()) {
	d.submit(task, func(failure Throwable) { panic(failure) })
}

func (d *limitedDispatcher) submit(task func(), reject func(Throwable)) {
	d.mu.Lock()
	d.ready = append(d.ready, laneWork{task, reject})
	start := d.running < d.limit
	if start {
		d.running++
	}
	d.mu.Unlock()
	if start {
		d.startLane()
	}
}
func (d *limitedDispatcher) startLane() {
	dispatchOwned(d.base, false, d.run, func(failure Throwable) {
		// An existing worker can drain the backlog. If the last
		// submission is rejected, every pending continuation must settle.
		d.mu.Lock()
		d.running--
		var pending []laneWork
		if d.running == 0 {
			pending = d.ready
			d.ready = nil
		}
		d.mu.Unlock()
		for _, work := range pending {
			work.reject(failure)
		}
	})
}
func (d *limitedDispatcher) run() {
	for steps := 0; ; steps++ {
		d.mu.Lock()
		if len(d.ready) == 0 {
			d.running--
			d.mu.Unlock()
			return
		}
		if steps >= 16 {
			d.mu.Unlock()
			d.startLane()
			return
		}
		work := d.ready[0]
		d.ready[0] = laneWork{}
		d.ready = d.ready[1:]
		if len(d.ready) == 0 {
			d.ready = nil
		}
		d.mu.Unlock()
		work.run()
	}
}
