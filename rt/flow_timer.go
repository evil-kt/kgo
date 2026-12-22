package rt

import (
	"context"
)

type flowTimerMode int

const (
	debounceMode flowTimerMode = iota
	sampleMode
	timeoutMode
)

func FlowDebounce[T any](source Flow[T], timeout func(T) int64) Flow[T] {
	return timedFlow(source, debounceMode, 0, timeout)
}
func FlowSample[T any](source Flow[T], period int64) Flow[T] {
	if period <= 0 {
		panic(NewIllegalArgumentException(Ptr("Sample period should be positive"), nil))
	}
	return timedFlow(source, sampleMode, period, nil)
}
func FlowTimeout[T any](source Flow[T], duration Duration) Flow[T] {
	return timedFlow(source, timeoutMode, duration.DelayMillis(), nil)
}

// One pending value and a cancellable select are enough for all three timer
// operators. A tick is represented by a nil *ChannelResult, so a received
// Kotlin null remains a real value. The source is always a structured child.
func timedFlow[T any](source Flow[T], mode flowTimerMode, interval int64, delayFor func(T) int64) Flow[T] {
	return func(ctx context.Context, emit func(context.Context, T)) {
		FlowScopeUnit(ctx, func(child context.Context, scope *Scope) {
			if mode == timeoutMode && interval <= 0 {
				panic(NewTimeoutCancellationException(Ptr("Timed out immediately"), nil))
			}
			capacity := 0
			if mode == sampleMode {
				capacity = ChannelConflated
			}
			values := ProduceChannel(scope, nil, capacity, func(c context.Context, p *KotlinProducer[T]) {
				source(c, p.Send)
			})
			MachineUnit(child, func(f *Frame) {
				f.OnExit(func(_ *Frame) { values.Cancel(NewChildCancelledException()) })
				var pending *ChannelResult[T]
				var timeout int64
				var ticks *SelectClause1[struct{}]
				if mode == sampleMode {
					ticker := flowTicker(scope, interval)
					f.OnExit(func(_ *Frame) { ticker.Cancel(NewChildCancelledException()) })
					ticks = OnReceive(ticker)
				}
				incoming := OnReceiveCatching(values)
				read := func(_ context.Context, item *ChannelResult[T]) *ChannelResult[T] { return item }
				tick := func(_ context.Context) *ChannelResult[T] { return nil }
				var loop func()
				flush := func(last bool) {
					value := pending.value
					pending = nil
					emit(f, value)
					if last {
						f.Then(3, f.End)
					} else {
						f.Then(2, loop)
					}
				}
				loop = func() {
					ThrowIfCancelled(f.Context)
					if mode == timeoutMode {
						timeout = interval
					}
					result := Select(f, false, func(b *SelectBuilder[*ChannelResult[T]]) {
						SelectRegister1(b, incoming, read)
						if ticks != nil {
							SelectRegister1(b, ticks, func(context.Context, struct{}) *ChannelResult[T] { return nil })
						} else if mode != debounceMode || pending != nil {
							SelectTimeout(b, timeout, tick)
						}
					})
					f.Then(1, func() {
						item := FrameResult(f, result)
						switch {
						case item == nil:
							if mode == timeoutMode {
								panic(NewTimeoutCancellationException(timeoutMessage(interval), nil))
							}
							if pending != nil {
								flush(false)
								return
							}
						case item.IsClosed():
							if item.cause != nil {
								panic(item.cause)
							}
							if mode == debounceMode && pending != nil {
								flush(true)
								return
							}
							f.End()
							return
						default:
							pending = item
							if mode == timeoutMode {
								flush(false)
								return
							}
							if mode == debounceMode {
								timeout = delayFor(item.value)
								if timeout < 0 {
									panic(NewIllegalArgumentException(Ptr("Debounce timeout should not be negative"), nil))
								}
								if timeout == 0 {
									flush(false)
									return
								}
							}
						}
						f.Then(4, loop)
					})
				}
				loop()
			})
		})
	}
}

// A rendezvous ticker keeps its current deadline when upstream emits.
// A slow collector delays the next tick without accumulating a backlog.
func flowTicker(scope *Scope, interval int64) *CoroutineChannel[struct{}] {
	return ProduceChannel(scope, nil, 0, func(ctx context.Context, p *KotlinProducer[struct{}]) {
		MachineUnit(ctx, func(f *Frame) {
			var wait func()
			wait = func() {
				Delay(f, interval)
				f.Then(1, func() {
					p.Send(f, struct{}{})
					f.Then(2, wait)
				})
			}
			wait()
		})
	})
}
