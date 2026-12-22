package rt

import (
	"sync"
	"testing"
)

func TestAtomics(t *testing.T) {
	a := NewAtomic(0)
	var workers sync.WaitGroup
	for range 24 {
		workers.Go(func() {
			for range 500 {
				AtomicAdd(a, 1, false)
			}
		})
	}
	workers.Wait()
	if a.Load() != 12000 || a.CompareAndExchange(12000, 2147483647) != 12000 || AtomicAdd(a, 1, true) != -2147483648 {
		t.Fatal(a)
	}
	x, y := Ptr(7), Ptr(7)
	ref := NewAtomic(x)
	if ref.CompareAndSet(y, nil) || !ref.CompareAndSet(x, nil) || ref.Load() != nil {
		t.Fatal("reference equality")
	}
	input := []int64{1, 2, 3}
	array := NewAtomicArray(input)
	input[0] = 0
	if array.At(0).Load() != 1 || array.At(1).Exchange(-1) != 2 || array.At(1).Load() != -1 {
		t.Fatal(array)
	}
}
