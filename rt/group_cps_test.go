package rt

import (
	"context"
	"testing"
	"time"
)

func TestGroupWaitLetsKotlinProducerRun(t *testing.T) {
	done := make(chan int, 1)
	go func() {
		result := RunBlockingCPS(func(ctx context.Context, s *Scope) int {
			return Machine[int](ctx, func(f *Frame) {
				q := make(chan int, 1)
				group := NewGroup(f.Context)
				var got int
				s.Launch(func(context.Context, *Scope) { q <- 37 })
				group.Go(func() { got = <-q })
				group.WaitFrame(f, true)
				f.Then(1, func() { ReturnValue(f, got+5) })
			})
		})
		done <- result
	}()
	select {
	case result := <-done:
		if result != 42 {
			t.Fatal(result)
		}
	case <-time.After(5 * time.Second):
		t.Fatal("native group blocked the event loop")
	}
}

func TestGroupContinuationFailure(t *testing.T) {
	cause := NewIllegalStateException(Ptr("child"), nil)
	failure := thrown(func() {
		RunBlockingCPSUnit(func(ctx context.Context, _ *Scope) {
			g := NewGroup(ctx)
			g.Go(func() { panic(cause) })
			g.WaitFrame(ctx, true)
		})
	})
	if failure != cause {
		t.Fatal(failure)
	}
}
