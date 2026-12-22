package rt

import "context"

// Close preserves already-buffered elements and sends that suspended before
// close. Cancel discards them and resumes every pending operation with cause.
func (c *CoroutineChannel[T]) Close(cause Throwable) bool {
	if c.user != nil {
		return c.user.sender.Close(cause)
	}
	if c.source != nil {
		return c.source.Close(cause)
	}
	return c.stop(cause, false)
}
func (c *CoroutineChannel[T]) Cancel(cause CancellationException) {
	if c.user != nil {
		c.user.cancel(cause)
		return
	}
	if c.source != nil {
		c.source.Cancel(cause)
		return
	}
	if cause == nil {
		cause = NewCancellationException(Ptr("Channel was cancelled"), nil)
	}
	c.stop(cause, true)
}
func (c *CoroutineChannel[T]) stop(cause Throwable, cancel bool) bool {
	if c.broadcast != nil {
		return c.broadcast.stop(cause, cancel)
	}
	c.mu.Lock()
	first := !c.closed
	if !first && (!cancel || c.cancelled) {
		c.mu.Unlock()
		return false
	}
	c.closed = true
	if first || c.cause == nil && cancel {
		c.cause = cause
	}
	handler := c.handler
	c.handler = nil
	raw := c.raw
	producer := c.producer
	var discarded []T
	var ready []func()
	if cancel {
		c.cancelled = true
		if c.undelivered != nil {
			discarded = c.buffer.Values()
		}
		c.buffer.Clear()
		for el := c.senders.Front(); el != nil; el = c.senders.Front() {
			s := c.senders.Remove(el).(*pendingSend[T])
			if finish := s.w.reserve(outcome{failure: cause}, cause, nil); finish != nil {
				ready = append(ready, finish)
			}
		}
	}
	for el := c.receivers.Front(); el != nil; el = c.receivers.Front() {
		r := c.receivers.Remove(el).(*pendingReceive[T])
		if finish := r.w.reserve(r.transform(c.closedResult()), nil, nil); finish != nil {
			ready = append(ready, finish)
		}
	}
	c.mu.Unlock()
	if first && c.subscription != nil {
		c.subscription.detach(c)
	}
	if raw != nil && raw.out != nil && first {
		first = CloseChannel(raw.out)
	}
	if cancel && producer != nil {
		producer.base().scope.task.cancel(cause)
	}
	for _, finish := range ready {
		finish()
	}
	if first && handler != nil {
		handler(cause)
	}
	var failure UndeliveredElementException
	for _, v := range discarded {
		failure = c.releaseLost(v, failure)
	}
	if failure != nil {
		panic(failure)
	}
	return first
}

func (c *CoroutineChannel[T]) InvokeOnClose(handler func(Throwable)) {
	if c.user != nil {
		c.user.sender.InvokeOnClose(handler)
		return
	}
	if c.source != nil {
		c.source.InvokeOnClose(handler)
		return
	}
	c.mu.Lock()
	if c.registered {
		c.mu.Unlock()
		panic(NewIllegalStateException(Ptr("Another handler was already registered"), nil))
	}
	c.registered = true
	if c.closed {
		cause := c.cause
		c.mu.Unlock()
		handler(cause)
		return
	}
	c.handler = handler
	c.mu.Unlock()
}

type KotlinProducer[T any] struct {
	*Scope
	*CoroutineChannel[T]
}

func ProduceChannel[T any](s scoper, with context.Context, capacity int, block func(context.Context, *KotlinProducer[T])) *CoroutineChannel[T] {
	return produceWithOverflow(s, with, capacity, BufferOverflowSuspend, block)
}
func produceWithOverflow[T any](s scoper, with context.Context, capacity int, overflow BufferOverflow, block func(context.Context, *KotlinProducer[T])) *CoroutineChannel[T] {
	return produceStarted(s, with, capacity, overflow, CoroutineStartDefault, block)
}

func produceStarted[T any](s scoper, with context.Context, capacity int, overflow BufferOverflow, mode CoroutineStart, block func(context.Context, *KotlinProducer[T])) *CoroutineChannel[T] {
	return produceChannel(s, with, capacity, overflow, mode, nil, block)
}

func ProduceWithCompletion[T any](s scoper, with context.Context, capacity int, mode CoroutineStart, completion func(Throwable), block func(context.Context, *KotlinProducer[T])) *CoroutineChannel[T] {
	return produceChannel(s, with, capacity, BufferOverflowSuspend, mode, completion, block)
}

func produceChannel[T any](s scoper, with context.Context, capacity int, overflow BufferOverflow, mode CoroutineStart, completion func(Throwable), block func(context.Context, *KotlinProducer[T])) *CoroutineChannel[T] {
	return runProducer(s, with, NewCoroutineChannel[T](capacity, overflow, nil), mode, completion, block)
}
func runProducer[T any](s scoper, with context.Context, c *CoroutineChannel[T], mode CoroutineStart, completion func(Throwable), block func(context.Context, *KotlinProducer[T])) *CoroutineChannel[T] {
	owner := s.scope()
	parent, base, dispatcher := owner.childContext(with)
	j := &producerHandle{job: &job{}, endpoint: c}
	c.producer = j
	t := newTask(parent, base, dispatcher, j, false, false, nil)
	// A producer normally delivers its failure via close. Only report an
	// uncaught exception when a previous close made that impossible.
	unhandled := t.reportUnhandled
	t.reportUnhandled = false
	t.listen(func(r outcome) {
		var cause Throwable
		if r.failure != nil {
			cause = ToThrowable(r.failure)
		}
		if !c.Close(cause) && cause != nil && !isCancellation(cause) && unhandled {
			reportTaskFailure(t.job.scope.ctx, cause)
		}
	})
	if completion != nil {
		OnJobCompletion(j, completion)
	}
	startTask(t, unitBody(func(ctx context.Context, scope *Scope) { block(ctx, &KotlinProducer[T]{scope, c}) }), mode)
	return c
}

func CancelChannelWithFailure[T any](ch *CoroutineChannel[T], failure Throwable) bool {
	cause, ok := failure.(CancellationException)
	if !ok {
		cause = NewCancellationException(Ptr("Channel was cancelled"), failure)
	}
	if ch.source != nil || ch.user != nil {
		if ch.IsClosedForSend() {
			return false
		}
		ch.Cancel(cause)
		return true
	}
	return ch.stop(cause, true)
}
