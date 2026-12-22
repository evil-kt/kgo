package rt

import (
	"container/list"
	"context"
	"sync"
)

// PermitPool backs kotlinx Semaphore and Mutex. The mutex used by Go below
// protects queue bookkeeping only. No Kotlin code runs while it is held.
type PermitPool struct {
	mu               sync.Mutex
	limit, available int
	mutex            bool
	owner            any
	queue            list.List
}

func (m *PermitPool) kotlinClassName() string {
	if m.mutex {
		return "kotlinx.coroutines.sync.Mutex"
	}
	return "kotlinx.coroutines.sync.Semaphore"
}

type permitWait struct {
	result outcome
	owner  any
	w      *suspension
}

func NewSemaphore(permits, acquired int) *PermitPool {
	if permits <= 0 || acquired < 0 || acquired > permits {
		panic(NewIllegalArgumentException(Ptr("Invalid permits or acquiredPermits"), nil))
	}
	return &PermitPool{limit: permits, available: permits - acquired}
}
func NewSuspendMutex(locked bool) *PermitPool {
	m := NewSemaphore(1, 0)
	m.mutex = true
	if locked {
		m.available = 0
	}
	return m
}
func sameOwner(a, b any) bool        { return referenceIdentity(a, b) }
func (m *PermitPool) Available() int { m.mu.Lock(); defer m.mu.Unlock(); return m.available }
func (m *PermitPool) Holds(owner any) bool {
	m.mu.Lock()
	defer m.mu.Unlock()
	return owner != nil && sameOwner(owner, m.owner)
}
func (m *PermitPool) tryLocked(owner any) bool {
	if m.mutex && owner != nil && sameOwner(owner, m.owner) {
		panic(NewIllegalStateException(Ptr("Mutex is already locked by the specified owner"), nil))
	}
	if m.available == 0 || m.queue.Len() != 0 {
		return false
	}
	m.available--
	m.owner = owner
	return true
}

func (m *PermitPool) Try(owner any) bool {
	m.mu.Lock()
	defer m.mu.Unlock()
	return m.tryLocked(owner)
}
func (m *PermitPool) Acquire(ctx context.Context, owner any) {
	f, ok := ctx.(*Frame)
	if !ok {
		MachineUnit(ctx, func(f *Frame) { m.Acquire(f, owner); f.Then(1, f.End) })
		return
	}
	m.mu.Lock()
	defer m.mu.Unlock()
	if m.tryLocked(owner) {
		return
	}
	ThrowIfCancelled(ctx)
	w := f.pause(true)
	item := m.queue.PushBack(&permitWait{owner: owner, w: w})
	w.onDispose(func() { m.mu.Lock(); m.queue.Remove(item); m.mu.Unlock() })
}

func (m *PermitPool) Release(owner any) {
	m.mu.Lock()
	if m.available >= m.limit || (m.mutex && owner != nil && !sameOwner(owner, m.owner)) {
		m.mu.Unlock()
		panic(NewIllegalStateException(Ptr("Permit was not held by this owner"), nil))
	}
	for {
		item := m.queue.Front()
		if item == nil {
			m.available++
			m.owner = nil
			m.mu.Unlock()
			return
		}
		pending := m.queue.Remove(item).(*permitWait)
		// Compete with cancellation and the other clauses while the
		// queue is locked. A losing clause never becomes the owner.
		finish := pending.w.reserve(pending.result, nil, func() { m.Release(pending.owner) })
		if finish != nil {
			m.owner = pending.owner
			m.mu.Unlock()
			finish()
			return
		}
	}
}

// OnLock joins the same FIFO queue as an ordinary lock call. A successful
// reservation transfers the permit exactly once. Prompt cancellation
// between reservation and dispatch releases it to the next waiter.
func OnLock(m *PermitPool) *SelectClause2[any, *PermitPool] {
	return &SelectClause2[any, *PermitPool]{source: m, register: func(_ context.Context, w *suspension, owner any, ready func(*PermitPool) outcome) {
		result := ready(m)
		m.mu.Lock()
		if owner != nil && sameOwner(owner, m.owner) {
			m.mu.Unlock()
			panic(NewIllegalStateException(Ptr("Mutex is already locked by the specified owner"), nil))
		}
		if m.available > 0 && m.queue.Len() == 0 {
			finish := w.reserve(result, nil, func() { m.Release(owner) })
			if finish != nil {
				m.available--
				m.owner = owner
			}
			m.mu.Unlock()
			if finish != nil {
				finish()
			}
			return
		}
		item := m.queue.PushBack(&permitWait{owner: owner, w: w, result: result})
		m.mu.Unlock()
		w.onDispose(func() { m.mu.Lock(); m.queue.Remove(item); m.mu.Unlock() })
	}}
}
