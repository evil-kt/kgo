package rt

import "context"

// Two selects can meet on a rendezvous channel. Both reservations must
// succeed before the value is consumed. The channel mutex is always outermost.
// A stable order prevents a cycle when two channels race to pair the same
// selections in opposite directions. Ordinary waiters never take two locks.
func reservePair(a *suspension, ar outcome, aLost func(), b *suspension, br outcome, bLost func()) (finish func(), aDone bool) {
	if a == b {
		return nil, true
	}
	first, second := a, b
	if a.selection > b.selection {
		first, second = b, a
	}
	first.mu.Lock()
	second.mu.Lock()
	defer first.mu.Unlock()
	defer second.mu.Unlock()
	if a.ready || b.ready {
		return nil, a.ready
	}
	f := a.reserveLocked(ar, nil, aLost)
	g := b.reserveLocked(br, nil, bLost)
	return func() { f(); g() }, false
}

func OnReceive[T any](c *CoroutineChannel[T]) *SelectClause1[T] {
	if c.user != nil {
		return c.user.receiver.OnReceive()
	}
	return &SelectClause1[T]{c.channelEndpoint(), func(ctx context.Context, w *suspension, ready func(T) outcome) {
		c.selectRead(ctx, w, func(r *ChannelResult[T]) outcome {
			if r.IsSuccess() {
				return ready(r.value)
			}
			if r.cause != nil {
				return outcome{failure: r.cause}
			}
			return outcome{failure: NewClosedReceiveChannelException(Ptr(channelClosed))}
		})
	}}
}
func OnReceiveCatching[T any](c *CoroutineChannel[T]) *SelectClause1[*ChannelResult[T]] {
	if c.user != nil {
		return c.user.receiver.OnReceiveCatching()
	}
	return &SelectClause1[*ChannelResult[T]]{c.channelEndpoint(), c.selectRead}
}
func OnSend[T any](c *CoroutineChannel[T]) *SelectClause2[T, *CoroutineChannel[T]] {
	if c.user != nil {
		return c.user.sender.OnSend()
	}
	return &SelectClause2[T, *CoroutineChannel[T]]{c.channelEndpoint(), func(ctx context.Context, w *suspension, value T, ready func(*CoroutineChannel[T]) outcome) {
		c.selectSend(ctx, w, value, ready(c))
	}}
}

func (c *CoroutineChannel[T]) selectRead(ctx context.Context, w *suspension, ready func(*ChannelResult[T]) outcome) {
	if c.user != nil {
		c.user.receiver.OnReceiveCatching().register(ctx, w, ready)
		return
	}
	if c.subscription != nil {
		defer c.subscription.onRead()
	}
	if c.source != nil {
		c.source.selectReadAny(ctx, w, projectReply(ready))
		return
	}
	c.mu.Lock()
	if c.raw != nil {
		c.mu.Unlock()
		panic(NewUnsupportedOperationException(Ptr("A raw Go channel does not support Kotlin select reservations"), nil))
	}
	if c.buffer.Len() > 0 {
		v := c.buffer.Get(0)
		finish := w.reserve(ready(&ChannelResult[T]{value: v}), nil, c.releaseValue(ctx, v))
		if finish == nil {
			c.mu.Unlock()
			return
		}
		c.buffer.RemoveAt(0)
		next, release := c.pairSender()
		if release != nil {
			c.buffer.AddLast(next)
		}
		c.mu.Unlock()
		if release != nil {
			release()
		}
		finish()
		return
	}
	for el := c.senders.Front(); el != nil; el = c.senders.Front() {
		sender := el.Value.(*pendingSend[T])
		result := ready(&ChannelResult[T]{value: sender.value})
		finish, done := reservePair(w, result, c.releaseValue(ctx, sender.value), sender.w, sender.reply, nil)
		if done {
			c.mu.Unlock()
			return
		}
		c.senders.Remove(el)
		if finish == nil {
			continue
		}
		sender.accepted = true
		c.mu.Unlock()
		finish()
		return
	}
	if c.closed {
		reply := ready(c.closedResult())
		c.mu.Unlock()
		w.complete(reply, nil)
		return
	}
	el := c.receivers.PushBack(&pendingReceive[T]{w, ctx, ready})
	c.mu.Unlock()
	w.onDispose(func() { c.mu.Lock(); c.receivers.Remove(el); c.mu.Unlock() })
}

func (c *CoroutineChannel[T]) selectSend(ctx context.Context, w *suspension, v T, reply outcome) {
	if c.user != nil {
		c.user.sender.OnSend().register(ctx, w, v, func(*CoroutineChannel[T]) outcome { return reply })
		return
	}
	if c.broadcast != nil {
		c.broadcast.send(nil, w, v, reply)
		return
	}
	if c.source != nil {
		c.source.selectSendAny(ctx, w, Erase(v), reply)
		return
	}
	c.mu.Lock()
	if c.raw != nil {
		c.mu.Unlock()
		panic(NewUnsupportedOperationException(Ptr("A raw Go channel does not support Kotlin select reservations"), nil))
	}
	if c.closed {
		err := closedSendFailure(c.cause)
		c.mu.Unlock()
		if w.resolve(nil, err) && c.undelivered != nil {
			c.discard(v, err)
		}
		return
	}
	for el := c.receivers.Front(); el != nil; el = c.receivers.Front() {
		receiver := el.Value.(*pendingReceive[T])
		result := receiver.transform(&ChannelResult[T]{value: v})
		finish, done := reservePair(w, reply, nil, receiver.w, result, c.releaseValue(receiver.context, v))
		if done {
			c.mu.Unlock()
			return
		}
		c.receivers.Remove(el)
		if finish == nil {
			continue
		}
		c.mu.Unlock()
		finish()
		return
	}
	if c.buffer.Len() < c.capacity || c.overflow != BufferOverflowSuspend {
		finish := w.reserve(reply, nil, nil)
		if finish == nil {
			c.mu.Unlock()
			return
		}
		var lost func()
		if c.buffer.Len() < c.capacity {
			c.buffer.AddLast(v)
		} else if c.overflow == BufferOverflowDropOldest {
			removed := c.buffer.RemoveAt(0)
			lost = func() { c.discard(removed, nil) }
			c.buffer.AddLast(v)
		} else {
			lost = func() { c.discard(v, nil) }
		}
		c.mu.Unlock()
		finish()
		if lost != nil {
			lost()
		}
		return
	}
	pending := &pendingSend[T]{w: w, context: ctx, value: v, reply: reply}
	el := c.senders.PushBack(pending)
	c.mu.Unlock()
	w.onDispose(func() {
		c.mu.Lock()
		c.senders.Remove(el)
		accepted := pending.accepted
		c.mu.Unlock()
		w.mu.Lock()
		cancelled := w.cancelledBeforeResume
		w.mu.Unlock()
		if !accepted && cancelled {
			c.reportLost(ctx, v)
		}
	})
}
