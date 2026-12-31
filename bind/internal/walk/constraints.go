package walk

import (
	"go/token"
	"go/types"

	"github.com/evil-kt/kgo/bind/internal/model"
)

// Go represents intersections by embedding interfaces, and a union may
// itself contain other interfaces. Collect candidate leaves only. Let
// go/types decide membership, including aliases, methods and comparable.
func (w *walker) constraintTerms(c types.Type) *[]model.Term {
	bound, ok := c.Underlying().(*types.Interface)
	if !ok || bound.IsMethodSet() {
		return nil
	}

	seen := map[types.Type]bool{}
	var candidates []types.Type
	var visit func(types.Type)
	visit = func(t types.Type) {
		t = types.Unalias(t)
		if seen[t] {
			return
		}
		seen[t] = true
		switch u := t.Underlying().(type) {
		case *types.Interface:
			for i := 0; i < u.NumEmbeddeds(); i++ {
				visit(u.EmbeddedType(i))
			}
		case *types.Union:
			for i := 0; i < u.Len(); i++ {
				visit(u.Term(i).Type())
			}
		default:
			candidates = append(candidates, t)
		}
	}
	visit(c)
	// For example, comparable alone is not a finite list of alternatives.
	if len(candidates) == 0 {
		return nil
	}

	// Testing only int cannot tell int from ~int. A fresh defined type with
	// that underlying representation is admitted only by a surviving ~ term.
	// Never widen a set with method restrictions using such a witness.
	terms := []model.Term{}
	var accepted []types.Type
	for _, t := range candidates {
		if !types.Satisfies(t, bound) {
			continue
		}
		duplicate := false
		for _, previous := range accepted {
			if types.Identical(t, previous) {
				duplicate = true
				break
			}
		}
		if duplicate {
			continue
		}
		accepted = append(accepted, t)
		tilde := false
		if _, defined := t.(*types.Named); !defined && bound.NumMethods() == 0 {
			witness := types.NewNamed(types.NewTypeName(token.NoPos, nil, "Witness", nil), t.Underlying(), nil)
			tilde = types.Satisfies(witness, bound)
		}
		terms = append(terms, model.Term{Tilde: tilde, Type: w.ref(t)})
	}
	return &terms
}
