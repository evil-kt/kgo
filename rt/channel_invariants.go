package rt

// Kotlin/Go uses a ring buffer and separate queues of frame reservations.
// Check their concrete invariants under the same lock as normal operations.
func (c *CoroutineChannel[T]) CheckQueue() {
	if c.source != nil {
		c.source.CheckQueue()
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	x := &c.buffer
	if x.size < 0 || x.size > len(x.values) || x.size > c.capacity ||
		x.head < 0 || x.head >= max(len(x.values), 1) {
		panic(NewIllegalStateException(Ptr("Invalid channel ring buffer"), nil))
	}
	if c.cancelled && (!c.closed || x.size != 0 || c.senders.Len() != 0) ||
		c.closed && c.receivers.Len() != 0 ||
		c.receivers.Len() != 0 && (x.size != 0 || c.senders.Len() != 0) ||
		c.senders.Len() != 0 && (x.size != c.capacity || c.overflow != BufferOverflowSuspend) {
		panic(NewIllegalStateException(Ptr("Inconsistent channel queues"), nil))
	}
	for item := c.senders.Front(); item != nil; item = item.Next() {
		s := item.Value.(*pendingSend[T])
		if s.w == nil || s.accepted {
			panic(NewIllegalStateException(Ptr("Invalid queued sender"), nil))
		}
	}
	for item := c.receivers.Front(); item != nil; item = item.Next() {
		r := item.Value.(*pendingReceive[T])
		if r.w == nil || r.transform == nil {
			panic(NewIllegalStateException(Ptr("Invalid queued receiver"), nil))
		}
	}
}

func (c *CoroutineChannel[T]) channelKind(kind string) bool {
	if c.user != nil {
		return false
	}
	if c.source != nil {
		return c.source.channelKind(kind)
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	switch kind {
	case "BroadcastChannel":
		return c.broadcast != nil
	case "BroadcastChannelImpl":
		return c.broadcast != nil && !c.broadcast.conflated && c.producer == nil
	case "ConflatedBroadcastChannel":
		return c.broadcast != nil && c.broadcast.conflated && c.producer == nil
	case "BufferedChannel":
		return c.broadcast == nil && c.producer == nil && c.raw == nil
	case "ConflatedBufferedChannel":
		return c.broadcast == nil && c.producer == nil && c.raw == nil && c.overflow != BufferOverflowSuspend
	}
	return false
}
