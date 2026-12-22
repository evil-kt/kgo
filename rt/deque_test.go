package rt

import (
	"math/rand/v2"
	"slices"
	"testing"
)

func TestDequeRingAgainstSlice(t *testing.T) {
	r := rand.New(rand.NewPCG(19, 41))
	d := NewDeque[int](1)
	var ref []int
	for step := 0; step < 20000; step++ {
		v := r.IntN(17)
		i := r.IntN(len(ref) + 1)
		op := r.IntN(9)
		if len(ref) > 150 {
			op = 4
		}
		if len(ref) == 0 {
			op = 0
		}
		switch op {
		case 0:
			d.AddFirst(v)
			ref = slices.Insert(ref, 0, v)
		case 1:
			d.AddLast(v)
			ref = append(ref, v)
		case 2:
			d.Insert(i, v)
			ref = slices.Insert(ref, i, v)
		case 3:
			d.InsertAll(i, []int{v, v + 1})
			ref = slices.Insert(ref, i, v, v+1)
		case 4, 5:
			if i == len(ref) {
				i--
			}
			if x := d.RemoveAt(i); x != ref[i] {
				t.Fatalf("wrong element %d", x)
			}
			ref = slices.Delete(ref, i, i+1)
		case 6:
			d.Remove(v)
			if j := slices.Index(ref, v); j >= 0 {
				ref = slices.Delete(ref, j, j+1)
			}
		case 7:
			d.Filter([]int{v}, false)
			ref = slices.DeleteFunc(ref, func(x int) bool { return x == v })
		case 8:
			if i < len(ref) {
				d.Set(i, v)
				ref[i] = v
			}
		}
		if !slices.Equal(d.Values(), ref) {
			t.Fatalf("step=%d have=%v want=%v", step, d.Values(), ref)
		}
	}
}
