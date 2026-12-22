package rt

import (
	"iter"
	"slices"
	"sync"
	"sync/atomic"
	"testing"
)

func TestKSequenceAcquire(t *testing.T) {
	opens, reads := 0, 0
	s := KSequenceFromFactory(func() Iterator[int] { opens++; return SliceIterable[int]{1, 2, 3}.Iterator() })
	x := KSequenceOnce(s)
	if KSequenceOnce(x) != x || !SameReference(WidenKSequence[any](x), x) {
		t.Fatal("view changed source identity")
	}
	if !SameReference(EmptyKSequence[int](), EmptyKSequence[string]()) ||
		SameReference(s, ReferenceSequence[int](s.All())) {
		t.Fatal("empty or independent sequence identity")
	}
	first := KSeqMap(x, func(i int) int { reads++; return i * 2 })
	if opens != 0 || reads != 0 {
		t.Fatal("operator evaluated input")
	}
	it := first.Iterator()
	if opens != 1 || reads != 0 {
		t.Fatalf("iterator acquired %d, read %d", opens, reads)
	}
	func() {
		defer func() {
			if _, ok := recover().(IllegalStateException); !ok {
				t.Fatal("did not reject second iterator")
			}
		}()
		x.Iterator()
	}()
	if it.Next() != 2 || reads != 1 {
		t.Fatal("first element or prefetch")
	}
	it.(interface{ Close() }).Close()
	if reads != 1 {
		t.Fatal("closing read more elements")
	}
	if got := slices.Collect(KSeqTake(s, 2).All()); !slices.Equal(got, []int{1, 2}) || opens != 2 {
		t.Fatalf("repeatable source %v, opens %d", got, opens)
	}
}

func TestKSequenceOnceNativeAndKotlin(t *testing.T) {
	var reads, winners, rejected atomic.Int32
	src := iter.Seq[int](func(yield func(int) bool) { reads.Add(1); yield(7) })
	once := KSequenceOnce(ReferenceSequence[int](src))
	// Acquiring the Go view is not a traversal.
	goView := once.All()
	var workers sync.WaitGroup
	for i := range 40 {
		workers.Go(func() {
			defer func() {
				if r := recover(); r != nil {
					if _, ok := r.(IllegalStateException); !ok {
						t.Errorf("unexpected failure %v", r)
					}
					rejected.Add(1)
				}
			}()
			if i%2 == 0 {
				if values := slices.Collect(goView); !slices.Equal(values, []int{7}) {
					t.Errorf("values %v", values)
				}
			} else {
				it := once.Iterator()
				if it.Next() != 7 || it.HasNext() {
					t.Error("Kotlin traversal")
				}
			}
			winners.Add(1)
		})
	}
	workers.Wait()
	if winners.Load() != 1 || rejected.Load() != 39 || reads.Load() != 1 {
		t.Fatalf("winners %d, rejected %d, reads %d", winners.Load(), rejected.Load(), reads.Load())
	}
}

func TestKSequenceUnstartedAndFailedFactories(t *testing.T) {
	calls := 0
	s := KSequenceOnce(KSequenceFromFactory(func() Iterator[int] { calls++; panic("factory") }))
	if KSeqTake(s, 0).Iterator().HasNext() {
		t.Fatal("take(0) returned a value")
	}
	attempt := func() (failure any) {
		defer func() { failure = recover() }()
		s.Iterator()
		return nil
	}
	if r := attempt(); r != "factory" {
		t.Fatalf("first call %v", r)
	}
	if _, ok := attempt().(IllegalStateException); !ok || calls != 1 {
		t.Fatal("factory failure did not consume right")
	}
}
