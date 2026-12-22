package rt

import (
	"context"
	"runtime"
	"sync"
)

// These explicit, closeable dispatchers own a fixed number of native
// workers. A parked continuation holds no worker, even in a one-thread
// context. The default and IO dispatchers remain ordinary Go worker pools.
type CloseableDispatcher interface {
	context.Context
	AutoCloseable
}
type threadPoolDispatcher struct {
	ContextElementBase
	queue                runnableQueue
	ready                *sync.Cond
	name                 string
	limit, running, idle int
	closed               bool
}

func NewFixedDispatcher(size int, name string) CloseableDispatcher {
	if size < 1 {
		panic(NewIllegalArgumentException(Ptr("At least one thread is required"), nil))
	}
	d := &threadPoolDispatcher{ContextElementBase: NewContextElement(DispatcherKey), name: name, limit: size}
	d.ready = sync.NewCond(&d.queue.mu)
	return d
}
func (d *threadPoolDispatcher) String() string { return d.name }
func (d *threadPoolDispatcher) Dispatch(ctx context.Context, task Runnable) {
	d.queue.mu.Lock()
	if d.closed {
		d.queue.mu.Unlock()
		// The JVM pool cancels late work, then dispatches to IO so that
		// the continuation's cleanup and completion handlers can still run.
		if j := ContextGet[Job](ctx, JobKey); j != nil {
			CancelJob(j, NewCancellationException(Ptr("The task was rejected"), nil))
		}
		ioPool.dispatch(task.Run)
		return
	}
	d.queue.ready = append(d.queue.ready, task.Run)
	if len(d.queue.ready) > d.idle && d.running < d.limit {
		d.running++
		go d.work()
	}
	d.ready.Signal()
	d.queue.mu.Unlock()
}
func (d *threadPoolDispatcher) work() {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	d.queue.mu.Lock()
	for {
		for len(d.queue.ready) == 0 && !d.closed {
			d.idle++
			d.ready.Wait()
			d.idle--
		}
		fn := d.queue.pop()
		if fn == nil {
			d.running--
			d.queue.mu.Unlock()
			return
		}
		d.queue.mu.Unlock()
		fn()
		d.queue.mu.Lock()
	}
}
func (d *threadPoolDispatcher) Close() {
	d.queue.mu.Lock()
	d.closed = true
	d.ready.Broadcast()
	d.queue.mu.Unlock()
}
