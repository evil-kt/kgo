package rt

import "context"

// Kotlin delegates and hand-written channels can interpose on either end.
// Keep these operations typed so a missing override fails at compile time.
type userSender[T any] interface {
	IsClosedForSend() bool
	Send(context.Context, T)
	TrySend(T) *ChannelResult[struct{}]
	Close(Throwable) bool
	InvokeOnClose(func(Throwable))
	OnSend() *SelectClause2[T, *CoroutineChannel[T]]
}
type userReceiver[T any] interface {
	IsClosedForReceive() bool
	IsEmpty() bool
	Receive(context.Context) T
	ReceiveCatching(context.Context) *ChannelResult[T]
	TryReceive() *ChannelResult[T]
	Iterator() *ChannelIterator[T]
	OnReceive() *SelectClause1[T]
	OnReceiveCatching() *SelectClause1[*ChannelResult[T]]
}
type userChannel[T any] struct {
	instance any
	sender   userSender[T]
	receiver userReceiver[T]
	cancel   func(CancellationException)
}

func UserChannel[T any](instance any, sender userSender[T], receiver userReceiver[T], cancel func(CancellationException)) *CoroutineChannel[T] {
	return &CoroutineChannel[T]{user: &userChannel[T]{instance, sender, receiver, cancel}}
}

// For a projected result the continuation must perform the conversion
// once the user implementation resumes, just as for native channel reads.
func (user *userChannel[T]) read(f *Frame, ready func(*ChannelResult[T]) outcome) outcome {
	if f == nil {
		return ready(user.receiver.TryReceive())
	}
	return outcome{value: Machine[any](f, func(child *Frame) {
		result := user.receiver.ReceiveCatching(child)
		child.Then(1, func() {
			ReturnValue(child, channelReply[any](ready(FrameResult(child, result))))
		})
	})}
}
