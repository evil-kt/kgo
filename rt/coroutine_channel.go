package rt

import (
	"container/list"
	"context"
	"math"
	"sync"
)

type BufferOverflow int

const (
	BufferOverflowSuspend BufferOverflow = iota
	BufferOverflowDropOldest
	BufferOverflowDropLatest
)
const (
	ChannelBuffered  = -2
	ChannelConflated = -1
	ChannelUnlimited = math.MaxInt32
)

func (b BufferOverflow) String() string {
	return [...]string{"SUSPEND", "DROP_OLDEST", "DROP_LATEST"}[b]
}

// CoroutineChannel implements a FIFO of suspended frames. No goroutine is
// allocated for a waiter, or for the channel. Only an explicit Go conversion
// uses a runtime chan. While mu is held no user code or dispatcher is called.
type CoroutineChannel[T any] struct {
	user                    *userChannel[T]
	mu                      sync.Mutex
	capacity                int
	overflow                BufferOverflow
	undelivered             func(T)
	buffer                  Deque[T]
	senders, receivers      list.List
	closed, cancelled       bool
	cause                   Throwable
	handler                 func(Throwable)
	registered              bool
	producer                Job
	source                  channelEndpoint
	broadcast, subscription *broadcastHub[T]
	raw                     *rawChannel[T]
}
type pendingSend[T any] struct {
	w        *suspension
	context  context.Context
	value    T
	accepted bool
	reply    outcome // selected send block, or zero for a plain send
}
type pendingReceive[T any] struct {
	w         *suspension
	context   context.Context
	transform func(*ChannelResult[T]) outcome
}

func NewCoroutineChannel[T any](capacity int, overflow BufferOverflow, undelivered func(T)) *CoroutineChannel[T] {
	switch capacity {
	case ChannelBuffered:
		capacity = 64
		if overflow != BufferOverflowSuspend {
			capacity = 1
		}
	case ChannelConflated:
		if overflow != BufferOverflowSuspend {
			panic(NewIllegalArgumentException(Ptr("CONFLATED requires the default overflow strategy"), nil))
		}
		capacity = 1
		overflow = BufferOverflowDropOldest
	case ChannelUnlimited:
		overflow = BufferOverflowSuspend
	case 0:
		if overflow != BufferOverflowSuspend {
			capacity = 1
		}
	default:
		if capacity < 0 {
			panic(NewIllegalArgumentException(Ptr("Negative channel capacity"), nil))
		}
	}
	return &CoroutineChannel[T]{capacity: capacity, overflow: overflow, undelivered: undelivered}
}

func (c *CoroutineChannel[T]) IsClosedForSend() bool {
	if c.user != nil {
		return c.user.sender.IsClosedForSend()
	}
	if c.source != nil {
		return c.source.IsClosedForSend()
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.closed
}
func (c *CoroutineChannel[T]) IsClosedForReceive() bool {
	if c.user != nil {
		return c.user.receiver.IsClosedForReceive()
	}
	if c.source != nil {
		return c.source.IsClosedForReceive()
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.raw != nil {
		return c.closed && len(c.raw.in) == 0
	}
	return c.closed && c.buffer.Len() == 0 && c.senders.Len() == 0
}
func (c *CoroutineChannel[T]) IsEmpty() bool {
	if c.user != nil {
		return c.user.receiver.IsEmpty()
	}
	if c.source != nil {
		return c.source.IsEmpty()
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.raw != nil {
		return !c.closed && len(c.raw.in) == 0
	}
	return !c.closed && c.buffer.Len() == 0 && c.senders.Len() == 0
}

func (c *CoroutineChannel[T]) closedResult() *ChannelResult[T] {
	return &ChannelResult[T]{state: resultClosed, cause: c.cause}
}
func closedSendFailure(cause Throwable) Throwable {
	if cause != nil {
		return cause
	}
	return NewClosedSendChannelException(Ptr(channelClosed))
}

// A receiver may have been cancelled concurrently but still be linked while
// its disposal waits on c.mu. Only a successful reservation takes the value.
func (c *CoroutineChannel[T]) pairReceiver(value T) func() {
	for el := c.receivers.Front(); el != nil; el = c.receivers.Front() {
		r := c.receivers.Remove(el).(*pendingReceive[T])
		reply := r.transform(&ChannelResult[T]{value: value})
		if finish := r.w.reserve(reply, nil, c.releaseValue(r.context, value)); finish != nil {
			return finish
		}
	}
	return nil
}

func (c *CoroutineChannel[T]) pairSender() (T, func()) {
	for el := c.senders.Front(); el != nil; el = c.senders.Front() {
		s := c.senders.Remove(el).(*pendingSend[T])
		if finish := s.w.reserve(s.reply, nil, nil); finish != nil {
			s.accepted = true
			return s.value, finish
		}
	}
	var zero T
	return zero, nil
}

func (c *CoroutineChannel[T]) send(f *Frame, v T) *ChannelResult[struct{}] {
	if c.user != nil {
		if f == nil {
			return c.user.sender.TrySend(v)
		}
		c.user.sender.Send(f, v)
		return nil
	}
	if c.broadcast != nil {
		return c.broadcast.send(f, nil, v, outcome{})
	}
	if c.source != nil {
		return c.source.sendAny(f, Erase(v))
	}
	c.mu.Lock()
	if c.closed {
		err := closedSendFailure(c.cause)
		c.mu.Unlock()
		if f != nil {
			c.discard(v, err)
			panic(err)
		}
		return &ChannelResult[struct{}]{state: resultClosed, cause: err}
	}
	if raw := c.raw; raw != nil {
		c.mu.Unlock()
		if f == nil {
			return TrySend(raw.out, v)
		}
		Send(f, raw.out, v)
		return nil
	}
	ok := &ChannelResult[struct{}]{}
	if finish := c.pairReceiver(v); finish != nil {
		c.mu.Unlock()
		finish()
		return ok
	}
	if c.buffer.Len() < c.capacity {
		c.buffer.AddLast(v)
		c.mu.Unlock()
		return ok
	}
	switch c.overflow {
	case BufferOverflowDropOldest:
		removed := c.buffer.RemoveAt(0)
		c.buffer.AddLast(v)
		c.mu.Unlock()
		c.discard(removed, nil)
		return ok
	case BufferOverflowDropLatest:
		c.mu.Unlock()
		if f != nil {
			c.discard(v, nil)
		}
		return ok
	}
	if f == nil {
		c.mu.Unlock()
		return &ChannelResult[struct{}]{state: resultFailed}
	}
	if f.Context.Err() != nil {
		// Release the undelivered value now but return control through
		// the queue, just like a receive that has to suspend.
		w := f.pause(true)
		c.mu.Unlock()
		reason := cancelledBy(f.Context)
		c.discard(v, reason)
		w.cancel(reason)
		return nil
	}
	s := &pendingSend[T]{w: f.pause(true), context: f.Context, value: v}
	el := c.senders.PushBack(s)
	// Register under the lock before another thread can take this sender.
	s.w.onDispose(func() {
		c.mu.Lock()
		c.senders.Remove(el)
		accepted := s.accepted
		c.mu.Unlock()
		if !accepted && c.undelivered != nil {
			c.reportLost(s.context, v)
		}
	})
	c.mu.Unlock()
	return nil
}

func (c *CoroutineChannel[T]) Send(ctx context.Context, v T) {
	if f, ok := ctx.(*Frame); ok {
		c.send(f, v)
		return
	}
	MachineUnit(ctx, func(f *Frame) { c.send(f, v) })
}
func (c *CoroutineChannel[T]) TrySend(v T) *ChannelResult[struct{}] { return c.send(nil, v) }

func (c *CoroutineChannel[T]) read(f *Frame, transform func(*ChannelResult[T]) outcome) outcome {
	if c.user != nil {
		return c.user.read(f, transform)
	}
	if c.subscription != nil {
		defer c.subscription.onRead()
	}
	if c.source != nil {
		return c.source.readAny(f, projectReply(transform))
	}
	c.mu.Lock()
	if raw := c.raw; raw != nil {
		c.mu.Unlock()
		return c.readRaw(f, raw, transform)
	}
	// A buffered receive admits the oldest waiting sender into the freed
	// slot, including senders which were waiting before a graceful close.
	if c.buffer.Len() > 0 {
		v := c.buffer.RemoveAt(0)
		next, finish := c.pairSender()
		if finish != nil {
			c.buffer.AddLast(next)
		}
		c.mu.Unlock()
		if finish != nil {
			finish()
		}
		return transform(&ChannelResult[T]{value: v})
	}
	if v, finish := c.pairSender(); finish != nil {
		c.mu.Unlock()
		finish()
		return transform(&ChannelResult[T]{value: v})
	}
	if c.closed {
		r := c.closedResult()
		c.mu.Unlock()
		return transform(r)
	}
	if f == nil {
		c.mu.Unlock()
		return transform(&ChannelResult[T]{state: resultFailed})
	}
	if f.Context.Err() != nil {
		// Receiving an immediately available value can still succeed
		// after cancellation. When the receive actually has to wait, the
		// cancellation is delivered by the dispatcher, in queue order.
		w := f.pause(true)
		c.mu.Unlock()
		w.cancel(cancelledBy(f.Context))
		return outcome{}
	}
	w := f.pause(true)
	el := c.receivers.PushBack(&pendingReceive[T]{w, f.Context, transform})
	w.onDispose(func() { c.mu.Lock(); c.receivers.Remove(el); c.mu.Unlock() })
	c.mu.Unlock()
	return outcome{}
}

func channelReply[R any](reply outcome) R {
	if reply.failure != nil {
		panic(reply.failure)
	}
	if act, ok := reply.value.(resumeAction); ok {
		reply.value = act()
	}
	return frameValue[R](reply.value)
}

func readChannel[T, R any](ctx context.Context, c *CoroutineChannel[T], transform func(*ChannelResult[T]) outcome) R {
	if f, ok := ctx.(*Frame); ok {
		return channelReply[R](c.read(f, transform))
	}
	return Machine[R](ctx, func(f *Frame) {
		result := channelReply[R](c.read(f, transform))
		f.Then(1, func() { ReturnValue(f, FrameResult(f, result)) })
	})
}
func (c *CoroutineChannel[T]) Receive(ctx context.Context) T {
	if c.user != nil {
		return c.user.receiver.Receive(ctx)
	}
	return readChannel[T, T](ctx, c, func(r *ChannelResult[T]) outcome {
		if r.IsSuccess() {
			return outcome{value: r.value}
		}
		if r.cause != nil {
			return outcome{failure: r.cause}
		}
		return outcome{failure: NewClosedReceiveChannelException(Ptr(channelClosed))}
	})
}
func receiveResult[T any](r *ChannelResult[T]) outcome { return outcome{value: r} }
func (c *CoroutineChannel[T]) ReceiveCatching(ctx context.Context) *ChannelResult[T] {
	if c.user != nil {
		return c.user.receiver.ReceiveCatching(ctx)
	}
	return readChannel[T, *ChannelResult[T]](ctx, c, receiveResult[T])
}
func (c *CoroutineChannel[T]) TryReceive() *ChannelResult[T] {
	return channelReply[*ChannelResult[T]](c.read(nil, receiveResult[T]))
}
func (c *CoroutineChannel[T]) Iterator() *ChannelIterator[T] {
	if c.user != nil {
		return c.user.receiver.Iterator()
	}
	return &ChannelIterator[T]{coroutine: c}
}
func (it *ChannelIterator[T]) hasNext(ctx context.Context) bool {
	if it.ready {
		return true
	}
	return readChannel[T, bool](ctx, it.coroutine, func(r *ChannelResult[T]) outcome {
		if r.IsClosed() {
			return outcome{value: resumeAction(func() any {
				if r.cause != nil {
					it.terminal = r.cause
					panic(r.cause)
				}
				it.terminal = NewClosedReceiveChannelException(Ptr(channelClosed))
				return false
			})}
		}
		return outcome{value: resumeAction(func() any { it.value, it.ready = r.value, true; return true })}
	})
}
