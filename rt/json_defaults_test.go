package rt

import (
	"encoding/json"
	"testing"
)

func TestJSONDefaultFields(t *testing.T) {
	type fields struct {
		Values *KArray[*int]         `json:"values"`
		Names  *KList[string]        `json:"items"`
		Counts *HashMap[string, int] `json:"counts"`
		Tags   *HashSet[string]      `json:"tags"`
		Other  *KList[string]        `json:"other"`
	}
	old := ReferenceArray([]*int{Ptr(1)})
	original := fields{old, SharedEmptyList[string](), SharedEmptyMap[string, int](), SharedEmptySet[string](), SharedEmptyList[string]()}
	dto := original
	const text = `{"values":[2,null,0],"items":["x"],"counts":{"a":3},"tags":["x","x"]}`
	if err := DecodeJSONFields([]byte(text), &dto); err != nil {
		t.Fatal(err)
	}
	if old.Len() != 1 || *old.Get(0) != 1 || original.Names.Len() != 0 || original.Counts.Len() != 0 || original.Tags.Len() != 0 ||
		dto.Other != original.Other || dto.Tags.Len() != 1 || dto.Values.Len() != 3 || dto.Values.Get(1) != nil ||
		*dto.Values.Get(2) != 0 || dto.Names.Get(0) != "x" || dto.Counts.GetValue("a") != 3 {
		t.Fatal("invalid decoded values or altered default")
	}
	if err := json.Unmarshal([]byte(`["one"]`), original.Names); err == nil {
		t.Fatal("mutated immutable list")
	}
	if err := json.Unmarshal([]byte(`{"key":42}`), original.Counts); err == nil {
		t.Fatal("mutated immutable map")
	}
	if err := json.Unmarshal([]byte(`["one"]`), original.Tags); err == nil {
		t.Fatal("mutated immutable set")
	}
	if err := json.Unmarshal([]byte(`["one"]`), JSONDestination(&original.Names)); err != nil || original.Names.Len() != 1 ||
		SharedEmptyList[string]().Len() != 0 {
		t.Fatal("root collection replacement", err)
	}
}

func TestJSONArrayAliasesAndErrors(t *testing.T) {
	values := []int{1, 2, 3}
	a := ReferenceArray(values)
	if err := json.Unmarshal([]byte("[0,null,9]"), a); err != nil {
		t.Fatal(err)
	}
	if values[2] != 9 || ProjectArray[any](a).Get(1) != nil {
		t.Fatal(values, ReferenceArrayText(a))
	}
	if err := json.Unmarshal([]byte("[4,5,{}]"), a); err == nil {
		t.Fatal("wrong type was accepted")
	}
	if err := json.Unmarshal([]byte("[4]"), a); err == nil {
		t.Fatal("size changed")
	}
	if b, err := json.Marshal(a); err != nil || string(b) != "[0,null,9]" {
		t.Fatal(string(b), err)
	}
	cycle := NewReferenceArray[any](1)
	cycle.Set(0, cycle)
	if _, err := json.Marshal(cycle); err == nil {
		t.Fatal("array cycle was accepted")
	}
}
