package rt

import (
	"slices"
	"sync"
	"testing"
)

func TestMonotoneUUIDClock(t *testing.T) {
	var sequence uuidSequence
	first := sequence.next(123456)
	second := sequence.next(123456)
	third := sequence.next(100000)
	if second.High() != first.High()+1 || third.High() != second.High()+1 {
		t.Fatal("repeated or decreasing clock lost ordering")
	}
	after := sequence.next(123458)
	if after.High()>>16 != 123458 || after.CompareTo(third) <= 0 {
		t.Fatal("clock did not advance")
	}
	for i := range 20000 {
		next := sequence.next(123458)
		if next.CompareTo(after) <= 0 || next[6]>>4 != 7 || next[8]>>6 != 2 {
			t.Fatalf("bad carry at %d", i)
		}
		after = next
	}
}

func TestConcurrentUUIDClock(t *testing.T) {
	var sequence uuidSequence
	const routines, total = 12, 12000
	results := make([]uint64, total)
	var wg sync.WaitGroup
	for worker := range routines {
		wg.Go(func() {
			for i := worker; i < total; i += routines {
				next := sequence.next(4500)
				if next[6]>>4 != 7 || next[8]>>6 != 2 {
					t.Error("wrong version or variant")
				}
				results[i] = next.High()
			}
		})
	}
	wg.Wait()
	slices.Sort(results)
	for i := 1; i < len(results); i++ {
		if results[i] <= results[i-1] {
			t.Fatalf("repeated timestamp and counter %d", i)
		}
	}
}

func TestZeroUUIDIdentity(t *testing.T) {
	if UUIDFromLongs(0, 0) != NilUuid || UUIDFromBytes(make([]byte, 16)) != NilUuid || ParseUUID(NilUuid.String(), 0, true) != NilUuid {
		t.Fatal("nil UUID was not canonicalized")
	}
}
