package rt

import (
	"context"
	"sync"
	"sync/atomic"
	"testing"
)

func TestProjectedContinuationSharedReservation(t *testing.T) {
	for range 50 {
		var winners atomic.Int32
		result := SuspendCancellable(context.Background(), func(original *CancellableContinuation[any]) {
			narrow := ProjectCancellable[int](original)
			erased := CastToken[*CancellableContinuation[any]](ErasedClass("kotlinx.coroutines.CancellableContinuation"), narrow)
			if erased != original || !SameReference(original, narrow) {
				t.Fatal("lost continuation identity")
			}
			var wg sync.WaitGroup
			for range 8 {
				wg.Go(func() {
					if token := narrow.TryResume(11, nil); token != nil {
						winners.Add(1)
						original.CompleteResume(token)
					}
				})
			}
			wg.Wait()
			if !original.IsCompleted() || !narrow.IsCompleted() || winners.Load() != 1 {
				t.Fatal("reservation not shared")
			}
		})
		if result != 11 {
			t.Fatalf("got %v", result)
		}
	}
}

func TestProjectedContinuationCancellation(t *testing.T) {
	count := 0
	err := thrown(func() {
		SuspendCancellable(context.Background(), func(original *CancellableContinuation[any]) {
			narrow := ProjectCancellable[string](original)
			narrow.InvokeOnCancellation(func(_ Throwable) { count++ })
			if failure := thrown(func() { original.InvokeOnCancellation(func(Throwable) { count++ }) }); failure == nil || failure.Kind() != "IllegalStateException" {
				t.Fatal("duplicate registration used a separate slot")
			}
			if !original.Cancel(nil) || !narrow.IsCancelled() {
				t.Fatal("lost cancellation")
			}
			narrow.Resume("done", func(Throwable) { count++ })
			if failure := thrown(func() { original.Resume("again", nil) }); failure == nil || failure.Kind() != "IllegalStateException" {
				t.Fatal("duplicate late resume accepted")
			}
		})
	})
	if _, ok := err.(CancellationException); !ok || count != 2 {
		t.Fatal(err, count)
	}
}
