package rt

import (
	"context"
	"strings"
	"testing"
)

func TestReadOnlyDeferredKeepsCancellation(t *testing.T) {
	origin := NewCompletable[int](nil)
	handle := ReadOnlyDeferred[int](origin)
	erased := ProjectDeferred[any](handle)
	if SameReference(handle, origin) || !SameReference(handle, erased) ||
		!IsJobType(erased, "Deferred", false) || IsJobType(erased, "CompletableDeferred", false) ||
		CastCompletableDeferred[any](erased, "CompletableDeferred", false, true) != nil {
		t.Fatal("the mutable handle escaped through a read-only projection")
	}
	if !origin.Complete(7) || erased.GetCompleted() != 7 || handle.Await(context.Background()) != 7 {
		t.Fatal("deferred completion was not shared")
	}
	next := NewCompletable[string](nil)
	ReadOnlyDeferred[string](next).Cancel()
	if !next.IsCancelled() {
		t.Fatal("read-only cancellation did not reach the task")
	}
}

func TestNamedDispatcherRejectionAndRecovery(t *testing.T) {
	direct := &rejectingQueue{ContextElementBase: NewContextElement(DispatcherKey), queue: make(testQueue, 4),
		reject: NewIllegalStateException(Ptr("busy"), nil)}
	name := "records"
	view := NamedLimitedDispatcher(direct, 1, &name)
	if ToString(view) != name {
		t.Fatal("wrong view name")
	}
	count := 0
	fn := RunnableFunc(func() { count++ })
	failure := thrown(func() { DispatchOn(view, EmptyContext, fn) })
	if e, ok := failure.(DispatchException); !ok || e.Cause() != direct.reject || !strings.Contains(*e.Message(), name) {
		t.Fatal("lost dispatcher rejection", failure)
	}
	// rejectingQueue deliberately enqueues the callback before rejecting
	// it. Process that stale callback independently of the subsequent one.
	direct.queue.advance(t)
	if count != 0 {
		t.Fatal("rejected callback ran", count)
	}
	direct.reject = nil
	DispatchOn(view, EmptyContext, fn)
	direct.queue.advance(t)
	if count != 1 {
		t.Fatal("rejected callback ran or a bounded lane was lost", count)
	}
}

func TestScopeDoesNotRestoreRemovedElements(t *testing.T) {
	RunBlockingOnUnit(NewCoroutineName("hidden"), func(ctx context.Context, _ *Scope) {
		parent := CurrentJob(ctx)
		view := ContextMinus(ContextMinus(ctx, DispatcherKey), NameKey)
		scope := ScopeFor(view)
		if elementsOf(scope.Context())[DispatcherKey] != nil || elementsOf(scope.Context())[NameKey] != nil {
			t.Fatal("the parent job reintroduced removed elements")
		}
		owner, base, d := scope.childContext(nil)
		if owner != parent.base().scope.task || d != defaultPool || elementsOf(base)[DispatcherKey] != DispatchersDefault ||
			elementsOf(base)[NameKey] != nil {
			t.Fatal("wrong child context")
		}
	})
}
