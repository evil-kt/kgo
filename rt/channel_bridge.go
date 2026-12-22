package rt

import "context"

// Go and Kotlin can share an ordinary buffered or rendezvous channel. Channels
// with Kotlin-only overflow policies have no lossless native Go projection.
type rawChannel[T any] struct {
	both chan T
	in   <-chan T
	out  chan<- T
}

func FromGoChannel[T any](ch chan T) *CoroutineChannel[T] {
	return &CoroutineChannel[T]{raw: &rawChannel[T]{ch, ch, ch}}
}
func FromGoReceive[T any](ch <-chan T) *CoroutineChannel[T] {
	return &CoroutineChannel[T]{raw: &rawChannel[T]{in: ch}}
}
func FromGoSend[T any](ch chan<- T) *CoroutineChannel[T] {
	return &CoroutineChannel[T]{raw: &rawChannel[T]{out: ch}}
}

func (c *CoroutineChannel[T]) AsGo() chan T          { return c.goChannel().both }
func (c *CoroutineChannel[T]) AsGoReceive() <-chan T { return c.goChannel().in }
func (c *CoroutineChannel[T]) AsGoSend() chan<- T    { return c.goChannel().out }

func (c *CoroutineChannel[T]) goChannel() *rawChannel[T] {
	if c.user != nil {
		panic(NewUnsupportedOperationException(Ptr("Custom Kotlin channels require an explicit Go adapter"), nil))
	}
	if c.broadcast != nil || c.subscription != nil {
		panic(NewUnsupportedOperationException(Ptr("Broadcast channels do not have a Go channel representation"), nil))
	}
	if c.source != nil {
		panic(NewUnsupportedOperationException(Ptr("A projected channel cannot change its Go element type"), nil))
	}
	c.mu.Lock()
	if c.raw != nil {
		raw := c.raw
		c.mu.Unlock()
		return raw
	}
	if c.capacity == ChannelUnlimited || c.overflow != BufferOverflowSuspend || c.undelivered != nil {
		c.mu.Unlock()
		panic(NewUnsupportedOperationException(Ptr("This channel capacity, overflow policy or delivery callback cannot be represented by a Go channel"), nil))
	}
	if c.closed && c.senders.Len() != 0 {
		c.mu.Unlock()
		panic(NewIllegalStateException(Ptr("Drain pending sends before converting a closed channel"), nil))
	}
	for e := c.receivers.Front(); e != nil; e = e.Next() {
		if e.Value.(*pendingReceive[T]).w.selection != 0 {
			c.mu.Unlock()
			panic(NewIllegalStateException(Ptr("Complete pending select clauses before exposing a Go channel"), nil))
		}
	}
	for e := c.senders.Front(); e != nil; e = e.Next() {
		if e.Value.(*pendingSend[T]).w.selection != 0 {
			c.mu.Unlock()
			panic(NewIllegalStateException(Ptr("Complete pending select clauses before exposing a Go channel"), nil))
		}
	}
	ch := make(chan T, c.capacity)
	raw := &rawChannel[T]{ch, ch, ch}
	for c.buffer.Len() != 0 {
		ch <- c.buffer.RemoveAt(0)
	}
	c.raw = raw
	closed := c.closed
	var senders []*pendingSend[T]
	var receivers []*pendingReceive[T]
	for e := c.senders.Front(); e != nil; e = c.senders.Front() {
		senders = append(senders, c.senders.Remove(e).(*pendingSend[T]))
	}
	for e := c.receivers.Front(); e != nil; e = c.receivers.Front() {
		receivers = append(receivers, c.receivers.Remove(e).(*pendingReceive[T]))
	}
	c.mu.Unlock()
	if closed {
		close(ch)
	}
	for _, s := range senders {
		queueNative(s.w, s.context, ch, true, true, func(w *suspension) {
			select {
			case ch <- s.value:
				w.resolve(nil, nil)
			case <-s.context.Done():
				w.cancel(cancelledBy(s.context))
			}
		})
	}
	for _, r := range receivers {
		c.waitRaw(r.w, r.context, raw, r.transform)
	}
	return raw
}

func (c *CoroutineChannel[T]) rawResult(r *ChannelResult[T]) *ChannelResult[T] {
	if !r.IsClosed() {
		return r
	}
	c.mu.Lock()
	first := !c.closed
	c.closed = true
	r.cause = c.cause
	handler := c.handler
	c.handler = nil
	c.mu.Unlock()
	if first && handler != nil {
		handler(r.cause)
	}
	return r
}
func (c *CoroutineChannel[T]) waitRaw(w *suspension, ctx context.Context, raw *rawChannel[T], transform func(*ChannelResult[T]) outcome) {
	queueNative(w, ctx, raw.in, false, true, func(w *suspension) {
		select {
		case v, open := <-raw.in:
			r := &ChannelResult[T]{value: v}
			if !open {
				r.state = resultClosed
				c.rawResult(r)
			}
			reply := transform(r)
			w.resolve(reply.value, reply.failure)
		case <-ctx.Done():
			w.cancel(cancelledBy(ctx))
		}
	})
}
func (c *CoroutineChannel[T]) readRaw(f *Frame, raw *rawChannel[T], transform func(*ChannelResult[T]) outcome) outcome {
	r := TryReceive(raw.in)
	if r.state != resultFailed || f == nil {
		return transform(c.rawResult(r))
	}
	ThrowIfCancelled(f.Context)
	c.waitRaw(f.pause(true), f.Context, raw, transform)
	return outcome{}
}
