package rt

import (
	"context"
	"slices"
	"sync"
	"testing"
	"time"
)

type tracingElement struct {
	ContextElementBase
	name    string
	events  *[]string
	current *string
}

func (e *tracingElement) KgoUpdateThreadContext(context.Context) any {
	previous := *e.current
	*e.current = e.name
	*e.events = append(*e.events, "+"+e.name)
	return previous
}
func (e *tracingElement) KgoRestoreThreadContext(_ context.Context, value any) {
	*e.events = append(*e.events, "-"+e.name)
	*e.current = ThreadState[string](value)
}

func TestThreadContextLeavesWorkerBetweenResumptions(t *testing.T) {
	current := "worker"
	var events []string
	a := &tracingElement{NewContextElement(&ContextKey{name: "a"}), "a", &events, &current}
	b := &tracingElement{NewContextElement(&ContextKey{name: "b"}), "b", &events, &current}
	dispatcher := &countedDispatcher{ContextElementBase: NewContextElement(DispatcherKey), queue: make(testQueue, 4)}
	parent := NewJob(nil, false)
	scope := ScopeFor(ContextPlus(ContextPlus(parent, dispatcher), ContextPlus(a, b)))
	task := scope.Launch(func(c context.Context, _ *Scope) {
		MachineUnit(c, func(f *Frame) {
			events = append(events, "start:"+current)
			// Synchronous delivery should not reinstall the current context.
			SuspendCoroutine(f, func(k Continuation[int]) { k.ResumeWith(ResultSuccess(5)) })
			f.Then(1, func() {
				events = append(events, "same:"+current)
				Yield(f)
				f.Then(2, func() {
					events = append(events, "resume:"+current)
					f.End()
				})
			})
		})
	})
	if current != "worker" || len(events) != 0 {
		t.Fatal("installed on submit", current, events)
	}
	dispatcher.queue.advance(t)
	if current != "worker" || task.IsCompleted() {
		t.Fatal("yield left state on the worker", current, events)
	}
	dispatcher.queue.advance(t)
	want := []string{"+a", "+b", "start:b", "same:b", "-b", "-a", "+a", "+b", "resume:b", "-b", "-a"}
	if current != "worker" || task.IsCancelled() || !task.IsCompleted() || !slices.Equal(events, want) {
		t.Fatalf("state %q, events %v, want %v", current, events, want)
	}
	Complete(parent, nil)
}

func TestThreadContextRemovedElementAndUnwind(t *testing.T) {
	var events []string
	current := "outside"
	key := &ContextKey{name: "marker"}
	a := &tracingElement{NewContextElement(key), "outer", &events, &current}
	b := &tracingElement{NewContextElement(key), "inner", &events, &current}
	without := ContextMinus(ContextPlus(a, ContextPlus(NewCoroutineName("other"), DispatchersUnconfined)), key)
	if activePlan(without) != nil {
		t.Fatal("minusKey retained callback")
	}
	RunBlockingOnUnit(a, func(ctx context.Context, _ *Scope) {
		MachineUnit(ctx, func(f *Frame) {
			WithContextUnit(f, b, func(c context.Context, _ *Scope) {
				MachineUnit(c, func(g *Frame) {
					g.OnExit(func(cleanup *Frame) { events = append(events, "finally:"+current) })
					Yield(g)
					g.Then(1, func() { events = append(events, "inside:"+current); g.End() })
				})
			})
			f.Then(1, func() { events = append(events, "outside:"+current); f.End() })
		})
	})
	want := []string{"+outer", "+inner", "-inner", "-outer", "+inner", "inside:inner", "finally:inner", "-inner", "+outer", "outside:outer", "-outer"}
	if current != "outside" || !slices.Equal(events, want) {
		t.Fatalf("state %q, events %v, want %v", current, events, want)
	}
}

// Exercise overlapping worker submissions. Each installed token must be
// restored once, in the context that created it, even under cancellation.
type trackedElement struct {
	ContextElementBase
	t        *testing.T
	mu       sync.Mutex
	installs int
	live     map[int]Job
}

func (e *trackedElement) KgoUpdateThreadContext(ctx context.Context) any {
	job := ContextGet[Job](ctx, JobKey)
	e.mu.Lock()
	defer e.mu.Unlock()
	e.installs++
	e.live[e.installs] = job
	return e.installs
}
func (e *trackedElement) KgoRestoreThreadContext(ctx context.Context, old any) {
	id := ThreadState[int](old)
	job := ContextGet[Job](ctx, JobKey)
	e.mu.Lock()
	defer e.mu.Unlock()
	if previous, ok := e.live[id]; !ok || previous == nil || previous != job {
		e.t.Errorf("invalid restore for installation %d", id)
	}
	delete(e.live, id)
}
func TestThreadContextConcurrentCancellation(t *testing.T) {
	trace := &trackedElement{ContextElementBase: NewContextElement(&ContextKey{name: "trace"}), t: t, live: make(map[int]Job)}
	parent := NewJob(nil, true)
	scope := ScopeFor(ContextPlus(ContextPlus(parent, DispatchersDefault), trace))
	for index := 0; index < 240; index++ {
		j := scope.Launch(func(c context.Context, _ *Scope) {
			MachineUnit(c, func(f *Frame) {
				Yield(f)
				f.Then(1, func() { Yield(f); f.Then(2, f.End) })
			})
		})
		if index%3 == 0 {
			j.Cancel()
		}
	}
	Complete(parent, nil)
	select {
	case <-parent.base().done:
	case <-time.After(8 * time.Second):
		t.Fatal("parent did not observe child completion")
	}
	trace.mu.Lock()
	defer trace.mu.Unlock()
	if trace.installs < 160*3 || len(trace.live) != 0 {
		t.Fatalf("installs %d, unreleased %v", trace.installs, trace.live)
	}
}
