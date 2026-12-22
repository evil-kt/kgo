package rt

import (
	"strings"
	"testing"
)

func TestAnnotationStorageAndNominalType(t *testing.T) {
	names := ReferenceArray([]string{"go", "kotlin"})
	makeStep := func(id int, items *KArray[string]) *AnnotationValue {
		return NewAnnotation("demo.Step", AnnotationArgument("order", id), AnnotationArgument("names", items))
	}
	step := makeStep(9, names)
	equal := makeStep(9, ReferenceArray([]string{"go", "kotlin"}))
	if SameReference(step, equal) || !step.Equals(equal) || step.HashCode() != equal.HashCode() {
		t.Fatal("annotation equality")
	}
	view := ReadAnnotation[*KArray[string]](step, "names")
	if view != names {
		t.Fatal("constructor array copied")
	}
	names.Set(0, "changed")
	view.Set(1, "last")
	if step.Equals(equal) || step.HashCode() != 1689151062 || step.String() != "@demo.Step(order=9, names=[changed, last])" {
		t.Fatal(step, step.HashCode())
	}
	codes := NewAnnotation("demo.Codes", AnnotationArgument("ids", []int{2, 4, 5}))
	if codes.HashCode() != 13220138 {
		t.Fatal(codes.HashCode())
	}
	stepClass := ClassToken[*AnnotationValue]("demo.Step")
	base := ClassToken[*AnnotationValue]("kotlin.Annotation")
	if !base.IsInstance(step) || !base.IsInstance(codes) || stepClass.IsInstance(codes) || !stepClass.IsInstance(step) {
		t.Fatal("different annotation types share a Go representation")
	}
	if DynamicClass(step).Equals(stepClass) || !DynamicClass(step).Equals(DynamicClass(equal)) {
		t.Fatal("annotation implementation token")
	}
	nested := NewAnnotation("demo.Route", AnnotationArgument("step", step))
	if !strings.Contains(nested.String(), step.String()) || ReadAnnotation[*AnnotationValue](nested, "step") != step {
		t.Fatal(nested)
	}
	if SafeTokenRef[*AnnotationValue](stepClass, codes) != nil {
		t.Fatal("invalid annotation cast")
	}
}
