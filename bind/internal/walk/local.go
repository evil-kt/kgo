package walk

import (
	"go/types"
	"sort"

	"github.com/evil-kt/kgo/bind/internal/model"
	"golang.org/x/tools/go/packages"
)

// LocalCallables supplements lexical structs and scalar calls. Its input
// can be incomplete, so it only admits method sets and function signatures
// closed over builtins and known declarations of this same package.
func LocalCallables(pkg *packages.Package, kotlin string, provided map[string]bool) *model.Package {
	g := newSignatureGraph([]*packages.Package{pkg})
	w := walker{pkg: pkg.Types, graph: g}
	api := &model.Package{Path: pkg.PkgPath, Name: pkg.Name, SchemaVersion: model.SchemaVersion,
		Native: &model.NativeInfo{KotlinPackage: &kotlin}}
	scope := pkg.Types.Scope()
	// Start with all possible names, then remove incomplete signatures to
	// a fixed point. Source order and lexical name order must not matter.
	known := make(map[string]bool)
	for _, n := range scope.Names() {
		o, ok := scope.Lookup(n).(*types.TypeName)
		if !ok {
			continue
		}
		switch u := o.Type().Underlying().(type) {
		case *types.Signature:
			known[n] = true
		case *types.Interface:
			known[n] = u.NumMethods() != 0
		default:
			known[n] = provided[n]
		}
	}
	for changed := true; changed; {
		changed = false
		for n, ok := range known {
			if !ok || provided[n] {
				continue
			}
			o := scope.Lookup(n).(*types.TypeName)
			body := o.Type().Underlying()
			if t, ok := o.Type().(*types.Alias); ok {
				body = t.Rhs()
			}
			if !localType(body, known) {
				delete(known, n)
				changed = true
			}
		}
	}
	for _, n := range scope.Names() {
		obj := scope.Lookup(n)
		switch o := obj.(type) {
		case *types.TypeName:
			if !known[n] || provided[n] {
				continue
			}
			decl := w.typeDecl(o)
			// Unresolved methods may have a signature depending on a type
			// outside this provisional package. Omit those members only.
			if named, ok := o.Type().(*types.Named); ok && decl.Kind != "interface" {
				var methods []model.Method
				for i := 0; i < named.NumMethods(); i++ {
					fn := named.Method(i)
					if !fn.Exported() || !localType(fn.Type(), known) {
						continue
					}
					sig := fn.Type().(*types.Signature)
					m := w.method(fn.Name(), sig, "")
					_, m.PointerRecv = sig.Recv().Type().(*types.Pointer)
					methods = append(methods, m)
				}
				sort.Slice(methods, func(i, j int) bool { return methods[i].Name < methods[j].Name })
				decl.Methods = methods
			}
			api.Types = append(api.Types, decl)
			if !o.IsAlias() {
				api.Native.Types = append(api.Native.Types, nativeFact(o, true))
			}
			addLocation(api.Native, pkg, n, o)
		case *types.Func:
			sig, ok := o.Type().(*types.Signature)
			if !ok || sig.Recv() != nil || n == "init" || n == "main" || !localType(sig, known) {
				continue
			}
			if sig.Results().Len() <= 3 && !localCallable(sig.Params(), provided) && !localCallable(sig.Results(), provided) {
				continue
			}
			api.Funcs = append(api.Funcs, w.funcDecl(o))
			addLocation(api.Native, pkg, n, o)
		}
	}
	if len(api.Funcs) == 0 && len(api.Types) == 0 {
		return nil
	}
	// These types have existing Kotlin declarations in GoDecls.kt. They
	// participate in lookup without emitting another constructor or class.
	for _, n := range scope.Names() {
		if !provided[n] || !known[n] {
			continue
		}
		o := scope.Lookup(n).(*types.TypeName)
		api.Types = append(api.Types, model.Type{Kind: "provided", Name: n})
		api.Native.Types = append(api.Native.Types, nativeFact(o, true))
		for key, it := range g.literals {
			if types.Implements(o.Type(), it) {
				api.Native.LocalImplementers = append(api.Native.LocalImplementers, model.LocalImplementer{Interface: key, Type: n})
			}
		}
	}
	sort.Slice(api.Native.LocalImplementers, func(i, j int) bool {
		a, b := api.Native.LocalImplementers[i], api.Native.LocalImplementers[j]
		if a.Interface != b.Interface {
			return a.Interface < b.Interface
		}
		return a.Type < b.Type
	})
	g.complete([]*model.Package{api})
	return api
}

func localCallable(t *types.Tuple, provided map[string]bool) bool {
	for i := 0; i < t.Len(); i++ {
		switch v := types.Unalias(t.At(i).Type()).(type) {
		case *types.Interface:
			if v.NumMethods() > 0 {
				return true
			}
		case *types.Named:
			if v.Obj().Pkg() != nil && !provided[v.Obj().Name()] {
				return true
			}
		}
	}
	return false
}

func localType(t types.Type, known map[string]bool) bool {
	ok := func(e types.Type) bool { return localType(e, known) }
	switch v := t.(type) {
	case *types.Basic:
		return v.Kind() != types.Invalid && v.Kind() != types.UnsafePointer
	case *types.Named:
		for i := 0; i < v.TypeArgs().Len(); i++ {
			if !ok(v.TypeArgs().At(i)) {
				return false
			}
		}
		return v.Obj().Pkg() == nil || known[v.Obj().Name()]
	case *types.Alias:
		return (v.Obj().Pkg() == nil || known[v.Obj().Name()]) && ok(types.Unalias(v))
	case *types.TypeParam:
		return true
	case *types.Slice:
		return ok(v.Elem())
	case *types.Pointer:
		return ok(v.Elem())
	case *types.Map:
		return ok(v.Key()) && ok(v.Elem())
	case *types.Signature:
		if !ok(v.Params()) || !ok(v.Results()) {
			return false
		}
		for i := 0; i < v.TypeParams().Len(); i++ {
			if !ok(v.TypeParams().At(i).Constraint()) {
				return false
			}
		}
		return true
	case *types.Tuple:
		for i := 0; i < v.Len(); i++ {
			if !ok(v.At(i).Type()) {
				return false
			}
		}
		return true
	case *types.Interface:
		if !v.IsMethodSet() || v.NumEmbeddeds() > 0 {
			return false
		}
		for i := 0; i < v.NumMethods(); i++ {
			if m := v.Method(i); !m.Exported() || !ok(m.Type()) {
				return false
			}
		}
		return true
	}
	return false
}
