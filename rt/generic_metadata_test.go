package rt

import (
	"context"
	"testing"
)

func TestTypeParameterSelfBound(t *testing.T) {
	build := func(key string) *KTypeParameter {
		return ParameterToken(key, "T", 0, false, func(self *KTypeParameter) []*KType {
			return []*KType{TypeToken(ErasedClass("kotlin.Comparable"), false, ProjectType(0, TypeToken(self, false)))}
		})
	}
	p, r, q := build("f#0"), build("f#0"), build("g#0")
	if p.Bounds[0].Arguments[0].Type.Classifier != p {
		t.Fatal("recursive bound did not close")
	}
	if p.Equals(q) || !p.Equals(r) || p.HashCode() != r.HashCode() {
		t.Fatal("parameter declaration equality")
	}
	if p.Bounds[0].String() != "kotlin.Comparable<T>" || !p.Bounds[0].Equals(r.Bounds[0]) {
		t.Fatal("bound comparison")
	}
}

type observedCount struct{ *ObservableProperty[int] }

func TestObservablePropertyProjection(t *testing.T) {
	holder := &observedCount{NewObservable(1, nil, nil)}
	holder.BindObservable(holder)
	view := ObservableView(holder)
	if !SameReference(view, holder) || view != holder.ObservableProperty {
		t.Fatal("lost owner")
	}
	view.SetValue(nil, nil, 2)
	if holder.GetValue(nil, nil) != 2 {
		t.Fatal("detached value")
	}
	var missing *observedCount
	if ObservableView(missing) != nil {
		t.Fatal("null projection")
	}
}

func TestContinuationProjectionDeliversOnce(t *testing.T) {
	var delivered []*Result[any]
	ctx := context.Background()
	sink := NewContinuation(ctx, func(value *Result[any]) { delivered = append(delivered, value) })
	narrower := ProjectContinuation[*int](sink)
	if narrower.Context() != ctx || !SameReference(narrower, sink) {
		t.Fatal("new identity")
	}
	narrower.ResumeWith(ResultSuccess(Ptr(5)))
	narrower.ResumeWith(ResultSuccess[*int](nil))
	cause := NewIllegalStateException(Ptr("test"), nil)
	narrower.ResumeWith(ResultFailure[*int](cause))
	if len(delivered) != 3 || delivered[0].Value() != 5 || delivered[1].Value() != nil || delivered[2].Exception() != cause {
		t.Fatal("incorrect payload")
	}
	if ProjectContinuation[any](narrower) != sink {
		t.Fatal("lost original callback")
	}
}
