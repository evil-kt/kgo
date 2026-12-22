package rt

import "testing"

func TestArrayAllocationIdentity(t *testing.T) {
	a, b := AllocateArray[[]int](0), AllocateArray[[]int](0)
	if a == nil || b == nil || !SameArray(a, a) || SameReference(a, b) {
		t.Fatal("empty allocation alias")
	}
	for _, size := range []int{0, 2, 40} {
		x := AllocateArray[[]struct{}](size)
		y := AllocateArray[[]struct{}](size)
		if len(x) != size || len(y) != size || SameArray(x, y) {
			t.Fatal("Unit allocation", size)
		}
	}
	if err := thrown(func() { AllocateArray[[]int](-1) }); err == nil || err.Kind() != "NegativeArraySizeException" {
		t.Fatal(err)
	}
}

func TestArrayObjectEqualityAndContent(t *testing.T) {
	a, b := []int{1, 2}, []int{1, 2}
	if ObjectEquals(a, b) || !ArrayContentEqual(a, b) || !ObjectEquals(a, a) {
		t.Fatal("equality")
	}
	if ArrayShallowEqual([][]int{a}, [][]int{b}) || !ArrayContentEqual([][]int{a}, [][]int{b}) {
		t.Fatal("nested content")
	}
	if ListOf(a).Equals(ListOf(b)) || !ListOf(a).Equals(ListOf(a)) {
		t.Fatal("nested list")
	}
	if ObjectHash(uint8(200)) != -56 || ObjectHash(uint16(65535)) != -1 || ObjectHash(Ptr(uint16(65535))) != -1 {
		t.Fatal("signed hash bits")
	}
	m := KotlinMapOf[[]int, int]()
	m.Put(a, 5)
	m.Put(b, 7)
	h := m.HashCode()
	a[0] = 123
	if value, ok := m.Get(a); !ok || value != 5 || m.Len() != 2 || h != m.HashCode() {
		t.Fatal("lost array key after mutation")
	}
	if !m.Copy().Has(a) || !m.Keys().Has(b) || m.Keys().Has([]int{1, 2}) {
		t.Fatal("inconsistent key view")
	}
	if KotlinSetOf(a, b, a).Len() != 2 {
		t.Fatal("set membership")
	}
	// The standalone source backend still models lists as bare slices.
	if HashSetOf([]int{1, 2}, []int{1, 2}).Len() != 1 {
		t.Fatal("legacy list keys")
	}
}
