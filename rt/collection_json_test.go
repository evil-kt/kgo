package rt

import (
	"encoding/json"
	"testing"
)

func TestCollectionsThroughJSON(t *testing.T) {
	type dto struct {
		Items *KList[*HashMap[string, int]] `json:"items"`
		Index *HashMap[int, *KList[int]]    `json:"index"`
		Tags  *HashSet[string]              `json:"tags"`
		Work  *Deque[int]                   `json:"work"`
	}
	const text = `{"items":[{"one":1,"two":2}],"index":{"7":[4,5]},"tags":["x","y"],"work":[21,42]}`
	var v dto
	if err := json.Unmarshal([]byte(text), &v); err != nil {
		t.Fatal(err)
	}
	if v.Items.Get(0).String() != "{one=1, two=2}" || v.Tags.Len() != 2 || v.Work.Get(1) != 42 {
		t.Fatal(v)
	}
	got, err := json.Marshal(v)
	if err != nil || string(got) != text {
		t.Fatal(string(got), err)
	}
	if err := json.Unmarshal([]byte(`{"z":1,"a":2,"z":3}`), v.Items.Get(0)); err != nil {
		t.Fatal(err)
	}
	if got := v.Items.Get(0).String(); got != "{one=1, two=2, z=3, a=2}" {
		t.Fatal(got)
	}
	if err := json.Unmarshal([]byte(`{"invalid":[1]}`), v.Index); err == nil {
		t.Fatal("invalid numeric key was accepted")
	}
	bytes, err := json.Marshal(ListOf[uint8](1, 200, 255))
	if err != nil || string(bytes) != "[1,200,255]" {
		t.Fatal(string(bytes), err)
	}
}

func TestCollectionJSONCycles(t *testing.T) {
	type node struct{ Links *KList[any] }
	children := ListOf[any]()
	children.Add(&node{Links: children})
	if _, err := json.Marshal(children); err == nil {
		t.Fatal("recursive collection was accepted")
	}
	direct := KotlinMapOf[string, any]()
	direct.Put("self", direct)
	if _, err := json.Marshal(direct); err == nil {
		t.Fatal("recursive map")
	}
	child := ListOf(1, 2)
	shared := ListOf(child, child)
	if raw, err := json.Marshal(shared); err != nil || string(raw) != "[[1,2],[1,2]]" {
		t.Fatal(string(raw), err)
	}
}
