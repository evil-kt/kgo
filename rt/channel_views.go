package rt

import "context"

// A channel view delegates every reservation to the same queue. In
// particular, widening a ReceiveChannel cannot insert a relay coroutine or
// acknowledge a value before the original receiver accepts it.
type channelEndpoint interface {
	openChannel() any
	broadcastValue() (any, bool, Throwable)
	CheckQueue()
	channelKind(string) bool
	IsClosedForSend() bool
	IsClosedForReceive() bool
	IsEmpty() bool
	Close(Throwable) bool
	Cancel(CancellationException)
	InvokeOnClose(func(Throwable))
	producerJob() Job
	sendAny(*Frame, any) *ChannelResult[struct{}]
	readAny(*Frame, func(int, any, Throwable) outcome) outcome
	selectReadAny(context.Context, *suspension, func(int, any, Throwable) outcome)
	selectSendAny(context.Context, *suspension, any, outcome)
	directions() (send, receive bool)
}

type channelSource interface{ channelEndpoint() channelEndpoint }

func (c *CoroutineChannel[T]) channelEndpoint() channelEndpoint {
	if c.source != nil {
		return c.source
	}
	return c
}
func (c *CoroutineChannel[T]) producerJob() Job { return c.producer }
func (c *CoroutineChannel[T]) directions() (bool, bool) {
	if c.user != nil {
		return c.user.sender != nil, c.user.receiver != nil
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.raw == nil || c.raw.out != nil, c.broadcast == nil && (c.raw == nil || c.raw.in != nil)
}
func (c *CoroutineChannel[T]) identitySource() any {
	if c.user != nil {
		return c.user.instance
	}
	if c.producer != nil {
		return c.producer
	}
	return c.channelEndpoint()
}
func (p *KotlinProducer[T]) identitySource() any { return p.producer }
func (c *CoroutineChannel[T]) sendAny(f *Frame, v any) *ChannelResult[struct{}] {
	return c.send(f, Widen[T](v))
}
func (c *CoroutineChannel[T]) readAny(f *Frame, ready func(int, any, Throwable) outcome) outcome {
	return c.read(f, func(r *ChannelResult[T]) outcome { return ready(r.state, Erase(r.value), r.cause) })
}
func (c *CoroutineChannel[T]) selectReadAny(ctx context.Context, w *suspension, ready func(int, any, Throwable) outcome) {
	c.selectRead(ctx, w, func(r *ChannelResult[T]) outcome { return ready(r.state, Erase(r.value), r.cause) })
}
func (c *CoroutineChannel[T]) selectSendAny(ctx context.Context, w *suspension, v any, reply outcome) {
	c.selectSend(ctx, w, Widen[T](v), reply)
}
func projectReply[T any](ready func(*ChannelResult[T]) outcome) func(int, any, Throwable) outcome {
	return func(state int, v any, cause Throwable) (reply outcome) {
		// A bad unchecked cast must fail the reader, not the sender that
		// happens to claim it under the queue lock.
		defer func() {
			if recover() != nil {
				reply = outcome{failure: CCE("channel element", "requested type")}
			}
		}()
		r := &ChannelResult[T]{state: state, cause: cause}
		if state == resultSuccess {
			r.value = Widen[T](v)
		}
		return ready(r)
	}
}

func endpointOf(v any) channelEndpoint {
	if isNilValue(v) {
		return nil
	}
	if wrapper, ok := v.(interface{ KgoChannel() any }); ok {
		v = wrapper.KgoChannel()
	}
	if source, ok := v.(channelSource); ok {
		return source.channelEndpoint()
	}
	return nil
}
func IsChannelType(v any, kind string, nullable bool) bool {
	if isNilValue(v) {
		return nullable
	}
	ep := endpointOf(v)
	if ep == nil {
		return false
	}
	if kind == "ProducerScope" {
		return ep.producerJob() != nil
	}
	if kind != "SendChannel" && kind != "ReceiveChannel" && kind != "Channel" {
		return ep.channelKind(kind)
	}
	send, receive := ep.directions()
	switch kind {
	case "SendChannel":
		return send
	case "ReceiveChannel":
		return receive
	case "Channel":
		return send && receive
	}
	return false
}
func ProjectChannel[T any](value any) *CoroutineChannel[T] {
	if isNilValue(value) {
		return nil
	}
	if same, ok := value.(*CoroutineChannel[T]); ok {
		return same
	}
	source := endpointOf(value)
	if source == nil {
		castFail(value, "kotlinx.coroutines.channels.Channel")
	}
	if same, ok := source.(*CoroutineChannel[T]); ok {
		return same
	}
	return &CoroutineChannel[T]{source: source, producer: source.producerJob()}
}
func CastChannel[T any](v any, kind string, nullable, safe bool) *CoroutineChannel[T] {
	if IsChannelType(v, kind, nullable) {
		return ProjectChannel[T](v)
	}
	if !safe {
		castFail(v, "kotlinx.coroutines.channels."+kind)
	}
	return nil
}
func ProjectProducerScope[T any](value any) *KotlinProducer[T] {
	if isNilValue(value) {
		return nil
	}
	if same, ok := value.(*KotlinProducer[T]); ok {
		return same
	}
	ch := ProjectChannel[T](value)
	if ch.producer == nil {
		castFail(value, "kotlinx.coroutines.channels.ProducerScope")
	}
	return &KotlinProducer[T]{ch.producer.base().scope, ch}
}
func CastProducerScope[T any](v any, kind string, nullable, safe bool) *KotlinProducer[T] {
	if IsChannelType(v, kind, nullable) {
		return ProjectProducerScope[T](v)
	}
	if !safe {
		castFail(v, "kotlinx.coroutines.channels."+kind)
	}
	return nil
}

// The coroutine returned by produce implements Job, Channel and
// ProducerScope. These views remain valid after the child has completed.
type producerHandle struct {
	*job
	endpoint channelEndpoint
}

func (p *producerHandle) channelEndpoint() channelEndpoint  { return p.endpoint }
func (p *producerHandle) Cancel()                           { p.endpoint.Cancel(nil) }
func (p *producerHandle) CancelAndJoin(ctx context.Context) { p.Cancel(); p.Join(ctx) }
func jobView(v any) any {
	v = unprojected(v)
	if source, ok := v.(channelSource); ok && !isNilValue(v) {
		if job := source.channelEndpoint().producerJob(); job != nil {
			return job
		}
	}
	return v
}
