package rt

import (
	"runtime"
	"sync"
	"testing"
)

func TestTupleProjectionIdentity(t *testing.T) {
	source := &Pair[int, string]{1, "word"}
	copy := &Pair[int, string]{1, "word"}
	first := WidenPair[any, string](source)
	second := WidenPair[any, any](first)
	token := ClassToken[*Pair[any, any]]("kotlin.Pair")
	erased := CastToken[*Pair[any, any]](token, source)
	if !SameReference(source, first) || !SameReference(source, second) || !SameReference(erased, second) ||
		!second.Equals(copy) || SameReference(second, copy) || SameReference(erased, WidenPair[any, any](copy)) {
		t.Fatal("projection must preserve identity separately from structural equality")
	}
	// A view and a sibling view still refer to one Kotlin object when
	// the original typed Go carrier has ceased to be reachable.
	source, first = nil, nil
	runtime.GC()
	if !SameReference(erased, second) || SameReference(copy, second) {
		t.Fatal("source reclamation changed the identity of live projections")
	}
	var wg sync.WaitGroup
	for range 8 {
		wg.Go(func() {
			for range 100 {
				item := WidenPair[int, any](second)
				if !SameReference(item, erased) || item.First != 1 || item.Second != "word" {
					t.Errorf("concurrent view of %v", item)
					return
				}
			}
		})
	}
	wg.Wait()
	triple := &Triple[int, string, int]{1, "ok", 2}
	if !SameReference(triple, WidenTriple[any, any, any](triple)) {
		t.Fatal("triple")
	}
}
