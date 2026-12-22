package rt

import (
	"context"
	"slices"
	"testing"
)

type customRequest struct{ *CoroutineBase[int] }

func TestCoroutineBaseSharesContextAndAwaitsChildren(t *testing.T) {
	parent := NewJob(nil, false)
	child := new(customRequest)
	var events []string
	AttachCoroutine(&child.CoroutineBase, child, parent.base().scope.ctx, true, false,
		func() { events = append(events, "start") },
		func(f Throwable) {
			if f != nil {
				t.Fatal(f)
			}
			events = append(events, "finishing")
		},
		func(value int) {
			if value != 17 {
				t.Fatal(value)
			}
			events = append(events, "complete")
		}, nil)
	if CurrentJob(child.Context()) != child || JobParent(child) != parent {
		t.Fatal("context identity")
	}
	if child.IsActive() || !child.Start() || child.Start() || !child.IsActive() {
		t.Fatal("start state")
	}
	observer := OnJobCompletion(child, func(Throwable) { events = append(events, "listener") })
	defer observer.Dispose()
	leaf := NewJob(child, false)
	child.ResumeWith(ResultSuccess(17))
	if child.IsCompleted() || !slices.Equal(events, []string{"start"}) {
		t.Fatal(events)
	}
	Complete(leaf, nil)
	if !child.IsCompleted() || !slices.Equal(events, []string{"start", "finishing", "complete", "listener"}) {
		t.Fatal(events)
	}
	if !Complete(parent, nil) || !parent.IsCompleted() {
		t.Fatal("parent retained a child")
	}
}

func TestCoroutineBaseFailurePrecedesResume(t *testing.T) {
	parent := NewJob(nil, true)
	child := new(customRequest)
	first := NewIllegalArgumentException(Ptr("first"), nil)
	next := NewIllegalArgumentException(Ptr("next"), nil)
	var seen []Throwable
	AttachCoroutine(&child.CoroutineBase, child, parent.base().scope.ctx, true, true, nil,
		func(f Throwable) { seen = append(seen, f) }, nil,
		func(f Throwable, handled bool) { seen = append(seen, f) })
	if !child.CancelCoroutine(first) || child.IsCompleted() || !child.IsCancelled() {
		t.Fatal("not cancelling")
	}
	if !slices.Equal(seen, []Throwable{first}) {
		t.Fatal("missing cancelling notification")
	}
	child.ResumeWith(ResultFailure[int](next))
	if !slices.Equal(seen, []Throwable{first, first}) || !slices.Equal(first.Suppressed(), []Throwable{next}) {
		t.Fatal("wrong failure identity")
	}
	if !parent.IsActive() {
		t.Fatal("failed supervisor")
	}
	parent.Cancel()
}

func TestCoroutineBaseExplicitStart(t *testing.T) {
	child := new(customRequest)
	value := 0
	AttachCoroutine(&child.CoroutineBase, child, EmptyContext, false, true, nil, nil, func(n int) { value = n }, nil)
	StartAbstract[int](child, CoroutineStartUndispatched, 21, func(ctx context.Context, n int) int {
		if CurrentJob(ctx) != child {
			t.Fatal("different job")
		}
		return n * 2
	})
	if !child.IsCompleted() || value != 42 {
		t.Fatal("no result", value)
	}
	defer func() {
		if _, ok := recover().(IllegalStateException); !ok {
			t.Fatal("duplicate completion accepted")
		}
	}()
	child.ResumeWith(ResultSuccess(3))
}
