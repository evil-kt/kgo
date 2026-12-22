package rt

import (
	"context"
	"runtime"
	"sync"
)

// A dispatcher queues runnable continuations. Parked ones are held only by
// a timer, a completion handler, or their continuation owner.
type dispatcher interface{ dispatch(func()) }

type runnableQueue struct {
	mu    sync.Mutex
	ready []func()
}

func (q *runnableQueue) pop() func() {
	if len(q.ready) == 0 {
		return nil
	}
	f := q.ready[0]
	q.ready[0] = nil
	q.ready = q.ready[1:]
	if len(q.ready) == 0 {
		q.ready = nil
	}
	return f
}

// The calling goroutine runs the event loop while runBlocking waits.
type eventLoop struct {
	runnableQueue
	wake chan struct{}
}

func newEventLoop() *eventLoop { return &eventLoop{wake: make(chan struct{}, 1)} }
func (l *eventLoop) dispatch(task func()) {
	l.mu.Lock()
	l.ready = append(l.ready, task)
	l.mu.Unlock()
	select {
	case l.wake <- struct{}{}:
	default:
	}
}
func (l *eventLoop) runOne() {
	for {
		l.mu.Lock()
		task := l.pop()
		l.mu.Unlock()
		if task != nil {
			task()
			return
		}
		<-l.wake
	}
}

type workerPool struct {
	runnableQueue
	limit, workers int
}

func (p *workerPool) dispatch(task func()) {
	p.mu.Lock()
	p.ready = append(p.ready, task)
	if p.workers < p.limit {
		p.workers++
		go p.run()
	}
	p.mu.Unlock()
}
func (p *workerPool) run() {
	for {
		p.mu.Lock()
		next := p.pop()
		if next == nil {
			p.workers--
			p.mu.Unlock()
			return
		}
		p.mu.Unlock()
		next()
	}
}

var defaultPool = &workerPool{limit: max(2, runtime.GOMAXPROCS(0))}
var ioPool = &workerPool{limit: max(64, runtime.GOMAXPROCS(0))}

func dispatchFor(contextValue context.Context, fallback dispatcher) dispatcher {
	if contextValue != nil {
		// A Job exposes its own execution context to Go. Passing the
		// Job as a Kotlin context element replaces only the Job, so it
		// must not smuggle its private dispatcher into the new child.
		elements := elementsOf(contextValue)
		if v := elements[DispatcherKey]; v != nil {
			// ContextPlus retains the active queue when only a Job/name
			// was replaced. Do not reuse an unrelated dispatch element.
			if previous, ok := contextValue.Value(dispatcherKey{}).(dispatcher); ok {
				if user, ok := previous.(*userDispatcher); ok && SameReference(user.element, v) {
					return user
				}
				if queue, ok := previous.(*unconfinedDispatcher); ok && v == DispatchersUnconfined {
					return queue
				}
			}
			contextValue = v
		} else if len(elements) != 0 {
			return fallback
		}
		if element, ok := contextValue.(dispatchElement); ok {
			loop := inlineLoop(fallback)
			if loop == nil {
				loop = &unconfinedDispatcher{}
			}
			return &userDispatcher{element: element, ctx: contextValue, inline: loop}
		}
		if d, ok := contextValue.Value(dispatcherKey{}).(dispatcher); ok {
			return d
		}
	}
	switch contextValue {
	case DispatchersDefault:
		return defaultPool
	case DispatchersIO:
		return ioPool
	case DispatchersUnconfined:
		if d, ok := fallback.(*unconfinedDispatcher); ok {
			return d
		}
		return &unconfinedDispatcher{}
	}
	return fallback
}

// Unconfined work starts on the invoking goroutine. A nested dispatch
// appends to the same trampoline, preserving FIFO order without recursive
// Go calls. After an actual suspension the resumer takes the idle queue.
type unconfinedDispatcher struct {
	runnableQueue
	draining bool
}

func (d *unconfinedDispatcher) dispatch(fn func()) {
	d.mu.Lock()
	if d.draining {
		d.ready = append(d.ready, fn)
		d.mu.Unlock()
		return
	}
	d.draining = true
	d.mu.Unlock()
	for {
		fn()
		d.mu.Lock()
		fn = d.pop()
		if fn == nil {
			d.draining = false
			d.mu.Unlock()
			return
		}
		d.mu.Unlock()
	}
}

type dispatcherKey struct{}

func contextDispatcher(ctx context.Context, fallback dispatcher) dispatcher {
	if ContextKeyOf(ctx) != nil {
		return dispatchFor(ctx, fallback)
	}
	if d, ok := ctx.Value(dispatcherKey{}).(dispatcher); ok {
		return d
	}
	return dispatchFor(ctx, fallback)
}
