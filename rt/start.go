package rt

import "context"

type CoroutineStart int

const (
	CoroutineStartDefault CoroutineStart = iota
	CoroutineStartLazy
	CoroutineStartAtomic
	CoroutineStartUndispatched
)

func (s CoroutineStart) String() string {
	return [...]string{"DEFAULT", "LAZY", "ATOMIC", "UNDISPATCHED"}[s]
}

func (t *task) setLazy(start func()) {
	t.mu.Lock()
	if t.job.scope.ctx.Err() != nil {
		t.mu.Unlock()
		t.bodyEnded(outcome{failure: cancelledBy(t.job.scope.ctx)})
		return
	}
	t.lazy = start
	t.mu.Unlock()
	stop := onContextCancelled(t.job.scope.ctx, func() {
		t.mu.Lock()
		discard := t.lazy != nil
		t.lazy = nil
		t.stopStart = nil
		t.mu.Unlock()
		if discard {
			t.bodyEnded(outcome{failure: cancelledBy(t.job.scope.ctx)})
		}
	})
	t.mu.Lock()
	if t.lazy != nil {
		t.stopStart = stop
		t.mu.Unlock()
	} else {
		t.mu.Unlock()
		stop()
	}
}

func (j *job) Start() bool {
	t := j.scope.task
	if t == nil {
		return false
	}
	t.mu.Lock()
	if t.lazy == nil || j.scope.ctx.Err() != nil {
		t.mu.Unlock()
		return false
	}
	start, stop := t.lazy, t.stopStart
	t.lazy, t.stopStart = nil, nil
	t.mu.Unlock()
	if stop != nil {
		stop()
	}
	start()
	return true
}
func (j *job) pendingStart() bool {
	t := j.scope.task
	if t == nil {
		return false
	}
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.lazy != nil
}

func (s *Scope) LaunchStart(ctx context.Context, mode CoroutineStart, block func(context.Context, *Scope)) Job {
	if !s.managed() {
		return s.Launch(block)
	}
	parent, base, d := s.childContext(ctx)
	j := &job{}
	t := newTask(parent, base, d, j, false, false, nil)
	startTask(t, unitBody(block), mode)
	return j
}

func AsyncStart[T any](s scoper, ctx context.Context, mode CoroutineStart, block func(context.Context, *Scope) T) *Deferred[T] {
	if !s.scope().managed() {
		return Async(s, block)
	}
	parent, base, disp := s.scope().childContext(ctx)
	d := new(Deferred[T])
	t := newTask(parent, base, disp, d, true, false, nil)
	startTask(t, block, mode)
	return d
}
func AsyncStartUnit(s scoper, ctx context.Context, mode CoroutineStart, block func(context.Context, *Scope)) *Deferred[struct{}] {
	return AsyncStart(s, ctx, mode, unitBody(block))
}
