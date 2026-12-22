package rt

import (
	"context"
	"testing"
)

type alternateKey struct{ id string }

func (k *alternateKey) HashCode() int { return 7 }
func (k *alternateKey) Equals(v any) bool {
	other, ok := v.(*alternateKey)
	return ok && other != nil && k.id == other.id
}

type numberedElement struct {
	ContextElementBase
	key *alternateKey
}

func (e *numberedElement) KgoContextKey() *ContextKey { return ContextKeyFrom(e.key) }
func TestValueContextKeys(t *testing.T) {
	key := &alternateKey{"x"}
	a := &numberedElement{key: key}
	b := &numberedElement{key: &alternateKey{"y"}}
	c := &numberedElement{key: &alternateKey{"x"}}
	initial := ContextPlus(a, b)
	ctx := ContextPlus(initial, c)
	if !SameReference(ContextKeyOf(a), key) || SameReference(ContextKeyOf(a), ContextKeyOf(c)) ||
		!EqualContextKeys(ContextKeyOf(a), c.key) {
		t.Fatal("identity and equality")
	}
	if ContextGet[context.Context](ctx, ContextKeyOf(a)) != c || ContextMinus(ctx, ContextKeyOf(a)) != b ||
		ContextGet[context.Context](initial, ContextKeyOf(c)) != a {
		t.Fatal("key replacement mutated wrong context")
	}
	order := ContextFold(ctx, "", func(acc string, item context.Context) string { return acc + item.(*numberedElement).key.id })
	if order != "yx" {
		t.Fatal(order)
	}
	if !Equals(ctx, ContextPlus(c, b)) {
		t.Fatal("order affected equality")
	}
}
