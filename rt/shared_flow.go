package rt

import (
	"container/list"
	"context"
	"math"
	"slices"
	"sync"
)

// A single ring is shared by all collectors. Consecutive logical indexes let
// each collector advance independently and distinguish replay from backlog.
// All fields except the local state-conflation check are protected by mu.
type subscriptionAction[T any] func(context.Context, func(context.Context, T))
type HotFlow[T any] struct {
	projected         hotAccess
	counter           bool
	source            *HotFlow[T]
	actions           []subscriptionAction[T]
	mu                sync.Mutex
	state             bool
	replay, capacity  int
	policy            BufferOverflow
	values            Deque[T]
	base, next, reset uint64
	subscriptions     []*flowSubscription
	senders           list.List
	rendezvous        *suspension
	subscriptionCount *HotFlow[int]
}
type flowSubscription struct {
	cursor uint64
	wait   *suspension
}
type flowSender[T any] struct {
	value T
	w     *suspension
}

func NewSharedFlow[T any](replay, extra int, overflow BufferOverflow) *HotFlow[T] {
	if replay < 0 || extra < 0 || replay == 0 && extra == 0 && overflow != BufferOverflowSuspend {
		panic(NewIllegalArgumentException(Ptr("Invalid SharedFlow buffer capacity or overflow strategy"), nil))
	}
	capacity := int(min(int64(replay)+int64(extra), int64(math.MaxInt32)))
	return &HotFlow[T]{replay: replay, capacity: capacity, policy: overflow}
}
func NewStateFlow[T any](initial T) *HotFlow[T] {
	h := NewSharedFlow[T](1, 0, BufferOverflowDropOldest)
	h.state = true
	h.values.AddLast(initial)
	h.next = 1
	return h
}
func (h *HotFlow[T]) Value() T {
	if h.projected != nil {
		return Widen[T](h.projected.hotValue())
	}
	if h.source != nil {
		return h.source.Value()
	}
	h.mu.Lock()
	defer h.mu.Unlock()
	return h.values.Edge(true, false)
}

// User-defined equals may execute arbitrary code. Test it outside mu, then
// check the monotonically increasing sequence before committing the update.
func (h *HotFlow[T]) update(expect *T, v T) bool {
	if h.projected != nil {
		if expect != nil {
			return h.projected.hotUpdate(Erase(*expect), Erase(v), true)
		}
		return h.projected.hotUpdate(nil, Erase(v), false)
	}
	if h.source != nil {
		panic(NewUnsupportedOperationException(Ptr("Read-only flow"), nil))
	}
	for {
		h.mu.Lock()
		previous, version := h.values.Edge(true, false), h.next
		h.mu.Unlock()
		if expect != nil && !Equals(previous, *expect) {
			return false
		}
		if Equals(previous, v) {
			return true
		}
		h.mu.Lock()
		if h.next != version {
			h.mu.Unlock()
			continue
		}
		h.appendLocked(v)
		ready := h.wakeLocked(nil)
		h.mu.Unlock()
		runResumes(ready)
		return true
	}
}
func (h *HotFlow[T]) CompareAndSet(expect, update T) bool { return h.update(&expect, update) }
func (h *HotFlow[T]) SetValue(v T)                        { h.update(nil, v) }
func (h *HotFlow[T]) replayIndex() uint64 {
	first := h.reset
	if h.next > uint64(h.replay) {
		first = max(first, h.next-uint64(h.replay))
	}
	return max(h.base, first)
}
func (h *HotFlow[T]) ReplayCache() []T {
	if h.projected != nil {
		return WidenList[T](h.projected.hotReplay())
	}
	if h.source != nil {
		return h.source.ReplayCache()
	}
	h.mu.Lock()
	defer h.mu.Unlock()
	start := h.replayIndex()
	xs := make([]T, 0, h.next-start)
	for i := start; i < h.next; i++ {
		xs = append(xs, h.values.Get(int(i-h.base)))
	}
	return xs
}
func (h *HotFlow[T]) ResetReplayCache() {
	if h.projected != nil {
		h.projected.ResetReplayCache()
		return
	}
	if h.source != nil {
		panic(NewUnsupportedOperationException(Ptr("Read-only flow"), nil))
	}
	if h.state {
		panic(NewUnsupportedOperationException(Ptr("MutableStateFlow cannot reset its replay cache"), nil))
	}
	h.mu.Lock()
	h.reset = h.next
	h.trimLocked()
	h.mu.Unlock()
}
func (h *HotFlow[T]) SubscriptionCount() *HotFlow[int] {
	if h.projected != nil {
		return h.projected.SubscriptionCount()
	}
	if h.source != nil {
		return h.source.SubscriptionCount()
	}
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.subscriptionCount == nil {
		// Counts are replayed, but brief transitions such as 0 -> 1 -> 0
		// must be observable by an already subscribed sharing policy.
		count := NewSharedFlow[int](1, math.MaxInt32, BufferOverflowDropOldest)
		count.counter = true
		count.TryEmit(len(h.subscriptions))
		h.subscriptionCount = count
	}
	return h.subscriptionCount
}
func (h *HotFlow[T]) countChanged(ready []func()) []func() {
	if c := h.subscriptionCount; c != nil {
		c.mu.Lock()
		c.appendLocked(len(h.subscriptions))
		ready = c.wakeLocked(ready)
		c.mu.Unlock()
	}
	return ready
}

func runResumes(ready []func()) {
	for _, finish := range ready {
		finish()
	}
}

// Schedule ready collectors in subscription order. Map iteration can
// interleave one emission in different orders even on a single dispatcher.
func (h *HotFlow[T]) wakeLocked(ready []func()) []func() {
	for _, s := range h.subscriptions {
		if s.wait == nil || s.cursor >= h.next {
			continue
		}
		if finish := s.wait.reserve(outcome{}, nil, nil); finish != nil {
			ready = append(ready, finish)
		}
		s.wait = nil
	}
	return ready
}
func (h *HotFlow[T]) slowestLocked() uint64 {
	cursor := h.next
	for _, s := range h.subscriptions {
		cursor = min(cursor, s.cursor)
	}
	return cursor
}
func (h *HotFlow[T]) trimLocked() {
	limit := min(h.replayIndex(), h.slowestLocked())
	for h.base < limit {
		h.values.RemoveAt(0)
		h.base++
	}
}
func (h *HotFlow[T]) fullLocked() bool {
	return len(h.subscriptions) != 0 && h.next-h.slowestLocked() >= uint64(h.capacity)
}
func (h *HotFlow[T]) appendLocked(value T) {
	if h.fullLocked() && h.capacity > 0 {
		// DROP_OLDEST skips entries for slow collectors only.
		for _, s := range h.subscriptions {
			s.cursor = max(s.cursor, h.next-uint64(h.capacity)+1)
		}
	}
	h.values.AddLast(value)
	h.next++
	h.trimLocked()
}

// An unbuffered emitter completes when every current subscriber has taken
// that slot. New subscribers start after it. A buffered emitter can resume
// when the item is admitted to the ring.
func (h *HotFlow[T]) admitLocked() []func() {
	var ready []func()
	h.trimLocked()
	if h.rendezvous != nil {
		if h.slowestLocked() != h.next {
			return nil
		}
		if finish := h.rendezvous.reserve(outcome{}, nil, nil); finish != nil {
			ready = append(ready, finish)
		}
		h.rendezvous = nil
	}
	for el := h.senders.Front(); el != nil; el = h.senders.Front() {
		if h.capacity > 0 && h.fullLocked() {
			break
		}
		req := h.senders.Remove(el).(*flowSender[T])
		if h.capacity == 0 && len(h.subscriptions) > 0 {
			req.w.mu.Lock()
			if req.w.ready {
				req.w.mu.Unlock()
				continue
			}
			h.rendezvous = req.w
			h.appendLocked(req.value)
			req.w.mu.Unlock()
			break
		}
		if finish := req.w.reserve(outcome{}, nil, nil); finish != nil {
			ready = append(ready, finish)
			h.appendLocked(req.value)
		}
	}
	return h.wakeLocked(ready)
}
func (h *HotFlow[T]) publish(f *Frame, value T) bool {
	if h.state {
		return h.update(nil, value)
	}
	h.mu.Lock()
	if h.fullLocked() {
		switch h.policy {
		case BufferOverflowDropLatest:
			h.mu.Unlock()
			return true
		case BufferOverflowSuspend:
			if f == nil {
				h.mu.Unlock()
				return false
			}
			if f.Context.Err() != nil {
				h.mu.Unlock()
				panic(cancelledBy(f.Context))
			}
			w := f.pause(true)
			el := h.senders.PushBack(&flowSender[T]{value, w})
			w.onDispose(func() {
				h.mu.Lock()
				h.senders.Remove(el)
				var ready []func()
				if h.rendezvous == w {
					// Cancelled while pending. A subscriber which already
					// consumed this entry cannot be rolled back.
					h.rendezvous = nil
					for _, s := range h.subscriptions {
						s.cursor = h.next
					}
					ready = h.admitLocked()
				}
				h.mu.Unlock()
				runResumes(ready)
			})
			ready := h.admitLocked()
			h.mu.Unlock()
			runResumes(ready)
			return true
		}
	}
	h.appendLocked(value)
	ready := h.wakeLocked(nil)
	h.mu.Unlock()
	runResumes(ready)
	return true
}
func (h *HotFlow[T]) TryEmit(value T) bool {
	if h.projected != nil {
		return h.projected.hotTryEmit(Erase(value))
	}
	if h.source != nil {
		panic(NewUnsupportedOperationException(Ptr("Read-only flow"), nil))
	}
	return h.publish(nil, value)
}
func (h *HotFlow[T]) Emit(ctx context.Context, value T) {
	if h.projected != nil {
		h.projected.hotEmit(ctx, Erase(value))
		return
	}
	if h.source != nil {
		panic(NewUnsupportedOperationException(Ptr("Read-only flow"), nil))
	}
	if f, ok := ctx.(*Frame); ok {
		h.publish(f, value)
		return
	}
	MachineUnit(ctx, func(f *Frame) { h.publish(f, value) })
}

func (h *HotFlow[T]) subscribe() *flowSubscription {
	h.mu.Lock()
	s := &flowSubscription{cursor: h.replayIndex()}
	h.subscriptions = append(h.subscriptions, s)
	ready := h.countChanged(nil)
	h.mu.Unlock()
	runResumes(ready)
	return s
}
func (h *HotFlow[T]) unsubscribe(s *flowSubscription) {
	h.mu.Lock()
	if index := slices.Index(h.subscriptions, s); index >= 0 {
		h.subscriptions = slices.Delete(h.subscriptions, index, index+1)
	}
	s.wait = nil
	ready := h.countChanged(h.admitLocked())
	h.mu.Unlock()
	runResumes(ready)
}
func (h *HotFlow[T]) take(f *Frame, s *flowSubscription) (T, bool) {
	h.mu.Lock()
	if s.cursor >= h.next {
		s.wait = f.pause(true)
		h.mu.Unlock()
		var zero T
		return zero, false
	}
	value := h.values.Get(int(s.cursor - h.base))
	s.cursor++
	ready := h.admitLocked()
	h.mu.Unlock()
	runResumes(ready)
	return value, true
}

// A subscription view has independent actions and shares the original
// replay buffer. Install the subscriber before executing any action.
// The user's action runs outside the shared-flow lock and can suspend.
func OnSubscription[T any](source *HotFlow[T], action func(context.Context, func(context.Context, T))) *HotFlow[T] {
	actions := append([]subscriptionAction[T](nil), source.actions...)
	if source.source != nil {
		source = source.source
	}
	return &HotFlow[T]{source: source, actions: append(actions, action)}
}
func (h *HotFlow[T]) AsFlow() Flow[T] {
	actions := h.actions
	for h.source != nil {
		h = h.source
	}
	if h.projected != nil {
		return h.projectedFlow(actions)
	}
	return func(ctx context.Context, emit func(context.Context, T)) {
		MachineUnit(ctx, func(f *Frame) {
			sub := h.subscribe()
			f.OnExit(func(_ *Frame) { h.unsubscribe(sub) })
			var previous T
			seen := false
			var loop func()
			loop = func() {
				ThrowIfCancelled(f.Context)
				v, ok := h.take(f, sub)
				if !ok {
					f.Then(1, loop)
					return
				}
				if h.state && seen && Equals(previous, v) {
					f.Then(1, loop)
					return
				}
				seen, previous = true, v
				emit(f, v)
				f.Then(2, loop)
			}
			if len(actions) == 0 {
				loop()
				return
			}
			index := 0
			var run func()
			run = func() {
				if index == len(actions) {
					loop()
					return
				}
				action := actions[index]
				index++
				action(f, safeCollector(f.Context, emit))
				f.Then(3, run)
			}
			run()
		})
	}
}
