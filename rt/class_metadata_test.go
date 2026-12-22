package rt

import (
	"sync"
	"testing"
)

func TestSharedRuntimeClassifiers(t *testing.T) {
	direct := NewRange[int, int](1, 5)
	stepped := direct.Step(1)
	rangeClass := ClassToken[*IntRange]("kotlin.ranges.IntRange")
	progression := ClassToken[*IntRange]("kotlin.ranges.IntProgression")
	if !rangeClass.IsInstance(direct) || rangeClass.IsInstance(stepped) || !progression.IsInstance(direct) ||
		!progression.IsInstance(stepped) || !DynamicClass(stepped).Equals(progression) {
		t.Fatal("a progression with step one is not a range")
	}
	if SafeTokenRef[*IntRange](rangeClass, stepped) != nil || CastToken[*IntRange](progression, direct) != direct {
		t.Fatal("cast failed to check the runtime classifier")
	}
	if SafeTokenRef[*TimeSource](ClassToken[*TimeSource]("kotlin.time.TestTimeSource"), MonotonicTime) != nil {
		t.Fatal("monotonic clock was accepted as a test clock")
	}
	if ClassToken[*Base64]("kotlin.io.encoding.Base64.Default").IsInstance(Base64UrlSafe) ||
		!ClassToken[*Base64]("kotlin.io.encoding.Base64").IsInstance(Base64Default) {
		t.Fatal("default Base64 instance was confused with its parent class")
	}
	err := NewIllegalStateException(Ptr("result"), nil)
	value := ResultFailure[string](err)
	token := ErasedClass("kotlin.Result")
	result := CastToken[*Result[any]](token, value)
	if !result.Equals(value) || result.Exception() != err || !token.Equals(DynamicClass(result)) {
		t.Fatal("a star-projected failure lost its exception or classifier")
	}
	timed := MeasureValue("ok", ZeroDuration)
	copy := CastToken[*TimedValue[any]](DynamicClass(timed), timed)
	if copy.Value != "ok" || !copy.Equals(timed) || !timed.Equals(copy) || timed.HashCode() != copy.HashCode() {
		t.Fatal("TimedValue lost its payload")
	}
}

func TestAtomicClassProjection(t *testing.T) {
	a := NewAtomicReference(3)
	items := NewAtomicReferenceArray([]int{4, 5})
	ref := ClassToken[*AtomicReference[any]]("kotlin.concurrent.atomics.AtomicReference")
	array := ClassToken[*AtomicReferenceArray[any]]("kotlin.concurrent.atomics.AtomicArray")
	if ref.IsInstance(NewAtomic(3)) || array.IsInstance(NewAtomicArray([]int{4, 5})) ||
		ClassToken[*AtomicInt]("kotlin.concurrent.atomics.AtomicInt").IsInstance(a) ||
		ClassToken[*AtomicIntArray]("kotlin.concurrent.atomics.AtomicIntArray").IsInstance(items) {
		t.Fatal("atomic reference and primitive classifiers must remain distinct")
	}
	cell := CastToken[*AtomicReference[any]](ref, a)
	view := CastToken[*AtomicReferenceArray[any]](array, items)
	if !SameReference(a, cell) || !SameReference(items, view) || cell.Load() != 3 || view.At(0).Load() != 4 {
		t.Fatal("star projection detached the storage")
	}
	var wg sync.WaitGroup
	for range 8 {
		wg.Go(func() {
			for range 100 {
				for {
					before := cell.Load().(int)
					if a.CompareAndSet(before, before+1) {
						break
					}
				}
				for {
					before := items.At(0).Load()
					if view.At(0).CompareAndSet(before, before+1) {
						break
					}
				}
			}
		})
	}
	wg.Wait()
	if cell.Load() != 803 || a.Load() != 803 || items.At(0).Load() != 804 || view.At(1).Load() != 5 {
		t.Fatal(cell, view)
	}
	x, y := Ptr(4), Ptr(4)
	box := NewAtomicReference(x)
	if box.CompareAndSet(y, nil) || box.CompareAndExchange(x, nil) != x || box.Load() != nil {
		t.Fatal("reference identity")
	}
}
