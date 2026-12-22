package rt

import (
	"sync"
	"sync/atomic"
	"testing"
)

func TestJobCancellingRegistrationAndDisposeRace(t *testing.T) {
	for range 80 {
		parent := NewJob(nil, false)
		job := NewCompletable[int](parent)
		var first, second, disposed atomic.Int32
		OnJobCompletionAt(job, true, true, func(Throwable) { first.Add(1) })
		h := OnJobCompletionAt(job, true, true, func(Throwable) { disposed.Add(1) })
		var workers sync.WaitGroup
		workers.Go(func() { OnJobCompletionAt(job, true, true, func(Throwable) { second.Add(1) }) })
		workers.Go(h.Dispose)
		workers.Go(func() { job.Complete(42) })
		workers.Go(parent.Cancel)
		workers.Wait()
		if !job.IsCompleted() || !parent.IsCompleted() || first.Load() != 1 || second.Load() != 1 || disposed.Load() > 1 {
			t.Fatalf("registration race %d %d %d", first.Load(), second.Load(), disposed.Load())
		}
		OnJobCompletionAt(job, false, false, func(Throwable) { t.Fatal("late observer without invokeImmediately") })
	}
}

func TestJobHandlerFailuresAreCollectedAfterAllObservers(t *testing.T) {
	job := NewJob(nil, false)
	var seen int
	a := NewIllegalArgumentException(Ptr("a"), nil)
	b := NewIllegalArgumentException(Ptr("b"), nil)
	OnJobCompletionAt(job, true, true, func(Throwable) { seen++; panic(a) })
	OnJobCompletion(job, func(Throwable) { seen++; panic(b) })
	OnJobCompletion(job, func(Throwable) { seen++ })
	var fault CompletionHandlerException
	func() {
		defer func() { fault, _ = recover().(CompletionHandlerException) }()
		job.Cancel()
	}()
	if !job.IsCompleted() || seen != 3 || fault == nil || fault.Cause() != a || len(fault.Suppressed()) != 1 || fault.Suppressed()[0] != b {
		t.Fatal("lost observer failure", seen, fault)
	}
}

func TestCompletableStarKeepsOriginalCell(t *testing.T) {
	value := NewCompletable[int](nil)
	star := CastCompletableDeferred[any](value, "CompletableDeferred", false, false)
	source := CastCompletableDeferred[int](star, "CompletableDeferred", false, false)
	if source != value || !SameReference(star, value) {
		t.Fatal("different job")
	}
	if !value.Complete(42) || star.GetCompleted() != 42 || star.Complete(7) {
		t.Fatal("projected state")
	}
	if IsJobType(NewJob(nil, false), "CompletableDeferred", false) {
		t.Fatal("job without a result")
	}
}
