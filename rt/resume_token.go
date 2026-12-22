package rt

import (
	"context"
	"sync"
)

// Reservation and publication are separate. A callback may reserve a value
// before updating its external data structure, then publish it after releasing
// its locks. Only a token belonging to this continuation may publish it.
type resumeToken struct {
	owner   *suspension
	once    sync.Once
	publish func()
}

func (c *CancellableContinuation[T]) tryComplete(r outcome, key any, lost func(Throwable)) any {
	r = c.slotValue(r)
	lost = guardCancellationHandler(c.context, lost)
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.token != nil {
		if key != nil && SameReference(c.key, key) {
			return c.token
		}
		return nil
	}
	w := c.wait
	w.mu.Lock()
	publish := w.reserveLocked(r, nil, nil)
	if publish != nil && lost != nil {
		w.onCancel = append(w.onCancel, lost)
	}
	w.mu.Unlock()
	if publish == nil {
		return nil
	}
	c.key = key
	c.token = &resumeToken{owner: w, publish: publish}
	return c.token
}
func (c *CancellableContinuation[T]) TryResume(value T, key any) any {
	return c.tryComplete(outcome{value: value}, key, nil)
}
func (c *CancellableContinuation[T]) TryResumeWithException(t Throwable) any {
	return c.tryComplete(outcome{failure: t}, nil, nil)
}
func (c *CancellableContinuation[T]) CompleteResume(token any) {
	reservation, ok := token.(*resumeToken)
	if !ok || reservation == nil || reservation.owner != c.wait {
		panic(NewIllegalStateException(Ptr("Invalid continuation resume token"), nil))
	}
	reservation.once.Do(func() { publish := reservation.publish; reservation.publish = nil; publish() })
}

func (c *CancellableContinuation[T]) resume(r outcome, lost func(Throwable)) {
	c.resumeOn(nil, r, lost)
}

func (c *CancellableContinuation[T]) ResumeUndispatched(d context.Context, value T) {
	c.resumeOn(d, outcome{value: value}, nil)
}
func (c *CancellableContinuation[T]) ResumeUndispatchedWithException(d context.Context, failure Throwable) {
	c.resumeOn(d, outcome{failure: failure}, nil)
}

// Only a matching dispatcher can bypass dispatch. The decision belongs
// to the winning reservation, so a late callback cannot alter the mode.
func (c *CancellableContinuation[T]) resumeOn(d context.Context, r outcome, lost func(Throwable)) {
	r = c.slotValue(r)
	lost = guardCancellationHandler(c.context, lost)
	direct := d != nil && SameReference(elementsOf(c.context)[DispatcherKey], d)
	w := c.wait
	w.mu.Lock()
	publish := w.reserveLocked(r, nil, nil)
	if publish != nil {
		w.direct = direct
	}
	cancelled := w.cancelled
	if !w.cancelledBeforeResume {
		cancelled = nil
	}
	if publish != nil && lost != nil {
		w.onCancel = append(w.onCancel, lost)
	}
	w.mu.Unlock()
	if publish != nil {
		publish()
		return
	}
	// One late result is permitted when cancellation won the race.
	if cancelled != nil && c.late.CompareAndSwap(false, true) {
		if lost != nil {
			callCancellationHandler(lost, cancelled)
		}
		return
	}
	resumeTwice()
}
func (c *CancellableContinuation[T]) Resume(value T, onCancellation func(Throwable)) {
	c.resume(outcome{value: value}, onCancellation)
}
func (c *CancellableContinuation[T]) ResumeResource(value T, onCancellation func(Throwable, T, context.Context)) {
	var release func(Throwable)
	if onCancellation != nil {
		release = func(t Throwable) { onCancellation(t, value, c.context) }
	}
	c.resume(outcome{value: value}, release)
}
func (c *CancellableContinuation[T]) TryResumeResource(value T, key any, onCancellation func(Throwable, T, context.Context)) any {
	var release func(Throwable)
	if onCancellation != nil {
		release = func(t Throwable) { onCancellation(t, value, c.context) }
	}
	return c.tryComplete(outcome{value: value}, key, release)
}
