package rt

import (
	"context"
	"runtime"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

func incrementLater(ctx context.Context, n int) int {
	return Machine[int](ctx, func(f *Frame) {
		Delay(f, 1)
		f.Then(1, func() {
			if f.Label() != 1 {
				panic("lost label")
			}
			ReturnValue(f, n+1)
		})
	})
}

func countFrames(ctx context.Context, n int) int {
	return Machine[int](ctx, func(f *Frame) {
		if n == 0 {
			ReturnValue(f, 0)
			return
		}
		next := countFrames(f, n-1)
		f.Then(1, func() { ReturnValue(f, FrameResult(f, next)+1) })
	})
}

func TestStacklessCallChain(t *testing.T) {
	if v := countFrames(context.Background(), 25000); v != 25000 {
		t.Fatal(v)
	}
	if v := incrementLater(context.Background(), 41); v != 42 {
		t.Fatal(v)
	}
}

func TestStructuredSuspension(t *testing.T) {
	var progress []int
	v := RunBlockingCPS(func(ctx context.Context, s *Scope) int {
		return Machine[int](ctx, func(f *Frame) {
			captured := 40
			child := Async(s, func(c context.Context, child *Scope) int {
				return Machine[int](c, func(g *Frame) {
					other := incrementLater(g, captured)
					g.Then(2, func() {
						child.Launch(func(ctx context.Context, s *Scope) {
							MachineUnit(ctx, func(h *Frame) {
								Delay(h, 2)
								h.Then(1, func() { progress = append(progress, 1) })
							})
						})
						ReturnValue(g, FrameResult(g, other))
					})
				})
			})
			value := child.Await(f)
			f.Then(1, func() {
				if !child.IsCompleted() {
					panic("early await")
				}
				progress = append(progress, 2)
				ReturnValue(f, FrameResult(f, value)+1)
			})
		})
	})
	if v != 42 || len(progress) != 2 || progress[0] != 1 || progress[1] != 2 {
		t.Fatal(v, progress)
	}
}

func TestStacklessParkedTasks(t *testing.T) {
	const n = 3000
	var started, closed int
	baseline := runtime.NumGoroutine()
	peak := baseline
	RunBlockingCPSUnit(func(ctx context.Context, s *Scope) {
		MachineUnit(ctx, func(f *Frame) {
			children := make([]Job, n)
			for i := range children {
				children[i] = s.Launch(func(ctx context.Context, _ *Scope) {
					MachineUnit(ctx, func(h *Frame) {
						started++
						h.OnExit(func(cleanup *Frame) { closed++ })
						Delay(h, 60000)
						h.Then(1, func() { panic("cancelled delay returned") })
					})
				})
			}
			Yield(f)
			f.Then(1, func() {
				peak = runtime.NumGoroutine()
				for _, c := range children {
					c.Cancel()
				}
				JoinAllList(f, children)
				f.Then(2, func() {
					if closed != n {
						panic("join before exit handlers")
					}
				})
			})
		})
	})
	t.Logf("%d parked tasks, active goroutines %d -> %d", n, baseline, peak)
	if started != n || closed != n || peak > baseline+32 {
		t.Fatal(started, closed, peak)
	}
}

func TestSuspendCleanupAndFailure(t *testing.T) {
	var cleaned bool
	err := NewIllegalArgumentException(Ptr("inner"), nil)
	defer func() {
		if v := recover(); v != err || !cleaned {
			t.Fatalf("result %v cleanup %v", v, cleaned)
		}
	}()
	RunBlockingCPSUnit(func(ctx context.Context, s *Scope) {
		s.Launch(func(c context.Context, _ *Scope) {
			MachineUnit(c, func(f *Frame) {
				f.OnExit(func(h *Frame) {
					WithContextUnit(h, NonCancellable, func(c context.Context, _ *Scope) {
						MachineUnit(c, func(inner *Frame) {
							Delay(inner, 1)
							inner.Then(1, func() { cleaned = true })
						})
					})
					h.Then(1, func() {})
				})
				AwaitCancellation(f)
				f.Then(1, func() { panic("unreachable") })
			})
		})
		s.Launch(func(context.Context, *Scope) { panic(err) })
	})
}

func TestFrameTimeout(t *testing.T) {
	pair := RunBlockingCPS(func(ctx context.Context, s *Scope) *Pair[int, bool] {
		return WithTimeoutPair(ctx, 2, func(c context.Context, _ *Scope) int {
			return Machine[int](c, func(f *Frame) {
				Delay(f, 6000)
				f.Then(1, func() { ReturnValue(f, 123) })
			})
		})
	})
	if pair == nil || pair.Second {
		t.Fatal(pair)
	}
}

func TestResumeOnceRaces(t *testing.T) {
	for range 100 {
		var wg sync.WaitGroup
		var winners atomic.Int32
		done := make(chan bool, 1)
		go func() {
			MachineUnit(context.Background(), func(f *Frame) {
				w := f.pause(false)
				for i := range 8 {
					wg.Add(1)
					go func() {
						defer wg.Done()
						if w.resolve(i, nil) {
							winners.Add(1)
						}
					}()
				}
				f.Then(1, func() {})
			})
			done <- true
		}()
		select {
		case <-done:
		case <-time.After(3 * time.Second):
			t.Fatal("lost wakeup")
		}
		wg.Wait()
		if winners.Load() != 1 {
			t.Fatalf("%d completions", winners.Load())
		}
	}
}
