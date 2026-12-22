package rt

import (
	"container/list"
	"context"
	"sync"
)

// Kotlin invokes cancellation handlers synchronously. A Go cancellation
// context closes Done immediately, but context.AfterFunc schedules its work
// on another goroutine. Keep ordered hooks for jobs owned by this runtime.
// The boundary to a foreign context still uses context.AfterFunc.
type cancellationKey struct{}
type cancellationHooks struct {
	done    <-chan struct{}
	mu      sync.Mutex
	fired   bool
	pending list.List
}

func onContextCancelled(ctx context.Context, fn func()) func() bool {
	if ctx.Done() == nil {
		return func() bool { return false }
	}
	hooks, _ := ctx.Value(cancellationKey{}).(*cancellationHooks)
	// WithTimeout or WithoutCancel can replace the cancellation boundary
	// while preserving Value. Only subscribe to an exact Done channel.
	if hooks == nil || hooks.done != ctx.Done() {
		if ctx.Err() != nil {
			fn()
			return func() bool { return false }
		}
		return context.AfterFunc(ctx, fn)
	}
	hooks.mu.Lock()
	if hooks.fired || ctx.Err() != nil {
		hooks.mu.Unlock()
		fn()
		return func() bool { return false }
	}
	item := hooks.pending.PushBack(fn)
	hooks.mu.Unlock()
	return func() bool {
		hooks.mu.Lock()
		defer hooks.mu.Unlock()
		if hooks.fired || item.Value == nil {
			return false
		}
		hooks.pending.Remove(item)
		item.Value = nil
		return true
	}
}

func (h *cancellationHooks) fire() {
	h.mu.Lock()
	if h.fired {
		h.mu.Unlock()
		return
	}
	h.fired = true
	// Detach the list before invoking user code. Completing a manual job,
	// starting another child or invoking cancel() again can re-enter here.
	next := h.pending.Front()
	h.mu.Unlock()
	for next != nil {
		entry := next
		next = entry.Next()
		fn := h.pending.Remove(entry).(func())
		entry.Value = nil
		fn()
	}
}

// A job links to its parent exactly once. Dispose that link on normal
// completion as well as cancellation. Only the first cancellation wins
// the Go cause and the one-shot Kotlin hooks.
func installCancellationHooks(s *Scope, parent context.Context) {
	h := &cancellationHooks{done: s.ctx.Done()}
	s.ctx = context.WithValue(s.ctx, cancellationKey{}, h)
	cancel := s.cancel
	stop := onContextCancelled(parent, func() {
		cancel(context.Cause(parent))
		h.fire()
	})
	s.cancel = func(cause error) {
		stop()
		cancel(cause)
		h.fire()
	}
}

func guardCancellationHandler(ctx context.Context, handler func(Throwable)) func(Throwable) {
	if handler == nil {
		return nil
	}
	return func(cause Throwable) {
		defer func() {
			if failure := recover(); failure != nil {
				reportTaskFailure(ctx, NewCompletionHandlerException("Exception in cancellation handler", ToThrowable(failure)))
			}
		}()
		handler(cause)
	}
}
