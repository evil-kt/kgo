package rt

import (
	"container/list"
	"context"
	"slices"
)

// A broadcast has one queue per subscriber. An enqueued send retains the
// set of subscriptions present at send time. No background reader and no
// per-subscriber goroutine are needed.
type broadcastHub[T any] struct {
	owner       *CoroutineChannel[T]
	subscribers []*CoroutineChannel[T]
	pending     list.List
	conflated   bool
	latest      T
	hasValue    bool
}
type broadcastSend[T any] struct {
	listeners []*CoroutineChannel[T]
	value     T
	wait      *suspension
	result    outcome
}

func NewBroadcastChannel[T any](capacity int) *CoroutineChannel[T] {
	switch capacity {
	case ChannelBuffered:
		capacity = 64
	case ChannelConflated:
	default:
		if capacity < 1 || capacity == ChannelUnlimited {
			panic(NewIllegalArgumentException(Ptr("Invalid broadcast channel capacity"), nil))
		}
	}
	owner := NewCoroutineChannel[T](capacity, BufferOverflowSuspend, nil)
	owner.broadcast = &broadcastHub[T]{owner: owner, conflated: capacity == ChannelConflated}
	return owner
}
func ConflatedBroadcast[T any](initial T) *CoroutineChannel[T] {
	c := NewBroadcastChannel[T](ChannelConflated)
	c.broadcast.latest, c.broadcast.hasValue = initial, true
	return c
}
func Broadcast[T any](s scoper, with context.Context, capacity int, mode CoroutineStart, completion func(Throwable), block func(context.Context, *KotlinProducer[T])) *CoroutineChannel[T] {
	return runProducer(s, with, NewBroadcastChannel[T](capacity), mode, completion, block)
}
func (c *CoroutineChannel[T]) OpenSubscription() *CoroutineChannel[T] {
	if c.source != nil {
		return ProjectChannel[T](c.source.openChannel())
	}
	b := c.broadcast
	sub := NewCoroutineChannel[T](c.capacity, c.overflow, nil)
	c.mu.Lock()
	if c.closed {
		cause := c.cause
		c.mu.Unlock()
		sub.Close(cause)
		return sub
	}
	sub.subscription = b
	if b.conflated && b.hasValue {
		sub.buffer.AddLast(b.latest)
	}
	b.subscribers = append(b.subscribers, sub)
	c.mu.Unlock()
	// A lazy producer starts only after its first receiver is registered.
	if c.producer != nil {
		c.producer.Start()
	}
	return sub
}
func (c *CoroutineChannel[T]) openChannel() any { return c.OpenSubscription() }

func (c *CoroutineChannel[T]) broadcastValue() (any, bool, Throwable) {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.closed {
		return nil, false, c.cause
	}
	return Erase(c.broadcast.latest), c.broadcast.hasValue, nil
}
func (c *CoroutineChannel[T]) BroadcastResult() *ChannelResult[T] {
	value, ok, cause := c.channelEndpoint().broadcastValue()
	if !ok {
		if cause != nil {
			return ChannelClosed[T](cause)
		}
		return ChannelFailure[T]()
	}
	return ChannelSuccess(Widen[T](value))
}
func (c *CoroutineChannel[T]) BroadcastValue() T {
	r := c.BroadcastResult()
	if r.IsSuccess() {
		return r.value
	}
	if r.cause != nil {
		panic(r.cause)
	}
	panic(NewIllegalStateException(Ptr("No value in broadcast channel"), nil))
}

// Lock the hub first and each subscription in registration order. A read
// never calls the hub while holding its own lock. Reserve the selection
// before touching any buffer. A losing offer cannot partially broadcast.
func (b *broadcastHub[T]) publishLocked(send broadcastSend[T]) ([]func(), bool) {
	for _, s := range send.listeners {
		s.mu.Lock()
	}
	defer func() {
		for _, s := range send.listeners {
			s.mu.Unlock()
		}
	}()
	if !b.conflated {
		for _, s := range send.listeners {
			if !s.closed && s.buffer.Len() >= s.capacity {
				return nil, false
			}
		}
	}
	var sender func()
	if send.wait != nil {
		sender = send.wait.reserve(send.result, nil, nil)
		if sender == nil {
			return nil, true
		}
	}
	if b.conflated {
		b.latest, b.hasValue = send.value, true
	}
	var ready []func()
	for _, s := range send.listeners {
		if s.closed {
			continue
		}
		if receiver := s.pairReceiver(send.value); receiver != nil {
			ready = append(ready, receiver)
		} else {
			if b.conflated {
				s.buffer.Clear()
			}
			s.buffer.AddLast(send.value)
		}
	}
	if sender != nil {
		ready = append(ready, sender)
	}
	return ready, true
}

// The queue owns a send until every remaining subscriber has room, or
// until the sender is cancelled. Unsubscription can unblock other senders.
func (b *broadcastHub[T]) send(f *Frame, w *suspension, v T, reply outcome) *ChannelResult[struct{}] {
	c := b.owner
	c.mu.Lock()
	if c.closed {
		failure := closedSendFailure(c.cause)
		c.mu.Unlock()
		if w != nil {
			w.resolve(nil, failure)
			return nil
		}
		if f != nil {
			panic(failure)
		}
		return ChannelClosed[struct{}](failure)
	}
	offer := broadcastSend[T]{b.subscribers, v, w, reply}
	if b.pending.Len() == 0 {
		if callbacks, ok := b.publishLocked(offer); ok {
			c.mu.Unlock()
			runResumes(callbacks)
			return ChannelSuccess(struct{}{})
		}
	}
	if w == nil {
		if f == nil {
			c.mu.Unlock()
			return ChannelFailure[struct{}]()
		}
		w = f.pause(true)
		offer.wait = w
	}
	offer.listeners = slices.Clone(b.subscribers)
	item := b.pending.PushBack(offer)
	c.mu.Unlock()
	w.onDispose(func() {
		c.mu.Lock()
		if item.Value == nil {
			c.mu.Unlock()
			return
		}
		b.pending.Remove(item)
		item.Value = nil
		callbacks := b.drainLocked()
		c.mu.Unlock()
		runResumes(callbacks)
	})
	return nil
}

func (b *broadcastHub[T]) onRead() {
	c := b.owner
	c.mu.Lock()
	callbacks := b.drainLocked()
	c.mu.Unlock()
	runResumes(callbacks)
}
func (b *broadcastHub[T]) detach(sub *CoroutineChannel[T]) {
	c := b.owner
	c.mu.Lock()
	if i := slices.Index(b.subscribers, sub); i >= 0 {
		b.subscribers = slices.Delete(b.subscribers, i, i+1)
	}
	callbacks := b.drainLocked()
	c.mu.Unlock()
	runResumes(callbacks)
}

func (b *broadcastHub[T]) drainLocked() []func() {
	c := b.owner
	var callbacks []func()
	for item := b.pending.Front(); item != nil; item = b.pending.Front() {
		send := item.Value.(broadcastSend[T])
		if c.cancelled {
			if wake := send.wait.reserve(outcome{failure: c.cause}, c.cause, nil); wake != nil {
				callbacks = append(callbacks, wake)
			}
		} else {
			ready, done := b.publishLocked(send)
			if !done {
				return callbacks
			}
			callbacks = append(callbacks, ready...)
		}
		b.pending.Remove(item)
		item.Value = nil
	}
	if c.closed {
		subs := b.subscribers
		b.subscribers = nil
		cancel, cause := c.cancelled, c.cause
		for _, sub := range subs {
			callbacks = append(callbacks, func() { sub.stop(cause, cancel) })
		}
	}
	return callbacks
}
func (b *broadcastHub[T]) stop(cause Throwable, cancel bool) bool {
	c := b.owner
	c.mu.Lock()
	first := !c.closed
	if !first && (!cancel || c.cancelled) {
		c.mu.Unlock()
		return false
	}
	c.closed = true
	c.cancelled = cancel
	if first || c.cause == nil {
		c.cause = cause
	}
	handler := c.handler
	c.handler = nil
	var zero T
	b.latest, b.hasValue = zero, false
	callbacks := b.drainLocked()
	c.mu.Unlock()
	if cancel && c.producer != nil {
		c.producer.base().scope.task.cancel(cause)
	}
	runResumes(callbacks)
	if first && handler != nil {
		handler(cause)
	}
	if !cancel && first && c.producer != nil {
		c.producer.Start()
	}
	return first
}
