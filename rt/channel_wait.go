package rt

import (
	"container/list"
	"context"
	"reflect"
	"sync"
)

// A native Go channel can have senders and receivers outside the dispatcher.
// Keep one reader and one writer per contended channel, not one goroutine per
// parked Kotlin frame. A cancelled entry unlinks itself even if an earlier
// entry on the same channel remains blocked. Empty queues are reclaimed.
type channelDirection struct {
	address uintptr
	send    bool
}

var channelWaits = struct {
	sync.Mutex
	pending map[channelDirection]*list.List
}{pending: make(map[channelDirection]*list.List)}

func waitNative(f *Frame, channel any, send bool, run func(*suspension)) {
	waitChannel(f, channel, send, true, run)
}
func waitChannel(f *Frame, channel any, send, cancellable bool, run func(*suspension)) {
	queueNative(f.pause(cancellable), f.Context, channel, send, cancellable, run)
}
func queueNative(w *suspension, ctx context.Context, channel any, send, cancellable bool, run func(*suspension)) {
	key := channelDirection{reflect.ValueOf(channel).Pointer(), send}
	channelWaits.Lock()
	q := channelWaits.pending[key]
	if q == nil {
		q = list.New()
		channelWaits.pending[key] = q
		go serviceNative(key, q)
	}
	e := q.PushBack(func() {
		defer func() {
			if failure := recover(); failure != nil {
				w.resolve(nil, failure)
			}
		}()
		if !cancellable || ctx.Err() == nil {
			run(w)
		} else {
			w.cancel(cancelledBy(ctx))
		}
	})
	channelWaits.Unlock()
	w.onDispose(func() {
		channelWaits.Lock()
		q.Remove(e)
		channelWaits.Unlock()
	})
}

func serviceNative(key channelDirection, q *list.List) {
	for {
		channelWaits.Lock()
		e := q.Front()
		if e == nil {
			delete(channelWaits.pending, key)
			channelWaits.Unlock()
			return
		}
		op := q.Remove(e).(func())
		channelWaits.Unlock()
		op()
	}
}

// Normalise the Go receive before handing it back to the caller.
func waitForValue[T any](f *Frame, ch <-chan T, received func(T, bool) outcome) {
	waitNative(f, ch, false, func(w *suspension) {
		select {
		case v, ok := <-ch:
			r := received(v, ok)
			w.resolve(r.value, r.failure)
		case <-f.Context.Done():
			w.cancel(cancelledBy(f.Context))
		}
	})
}

// Native Go channel operations preserve their non-cancellable semantics even
// when called from a cancelled coroutine's cleanup. A closed receive yields
// the Go zero value. kotlinx.coroutines channels use the cancellable path.
func NativeSend[T any](f *Frame, ch chan<- T, v T) {
	select {
	case ch <- v:
		return
	default:
	}
	waitChannel(f, ch, true, false, func(w *suspension) { ch <- v; w.resolve(nil, nil) })
}
func NativeReceive[T any](f *Frame, ch <-chan T) T {
	select {
	case v := <-ch:
		return v
	default:
	}
	waitChannel(f, ch, false, false, func(w *suspension) { w.resolve(<-ch, nil) })
	var zero T
	return zero
}
