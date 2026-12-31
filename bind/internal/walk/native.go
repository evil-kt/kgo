package walk

import (
	"go/ast"
	"go/token"
	"go/types"
	"sort"

	"github.com/evil-kt/kgo/bind/internal/model"
	"golang.org/x/tools/go/packages"
)

// Native gets facts that cannot be inferred from exported fields or spelling.
// An unexported field can make a struct incomparable, a promoted method can
// exist only on the pointer, and an alias can refer to another package.
func Native(p *packages.Package) *model.NativeInfo {
	info := &model.NativeInfo{}
	location := func(name string, o types.Object) { addLocation(info, p, name, o) }
	seen := map[types.Type]bool{}
	named := map[*types.TypeName]bool{}
	var reference func(types.Type)
	reference = func(t types.Type) {
		if t == nil || seen[t] {
			return
		}
		seen[t] = true
		switch v := t.(type) {
		case *types.Alias:
			reference(v.Rhs())
		case *types.Named:
			for i := 0; i < v.TypeArgs().Len(); i++ {
				reference(v.TypeArgs().At(i))
			}
			obj := v.Obj()
			if obj.Pkg() == nil || named[obj] {
				return
			}
			named[obj] = true
			fact := nativeFact(obj, obj.Pkg() == p.Types)
			info.Types = append(info.Types, fact)
		case *types.Pointer:
			reference(v.Elem())
		case *types.Array:
			reference(v.Elem())
		case *types.Slice:
			reference(v.Elem())
		case *types.Map:
			reference(v.Key())
			reference(v.Elem())
		case *types.Chan:
			reference(v.Elem())
		case *types.Signature:
			reference(v.Params())
			reference(v.Results())
			for i := 0; i < v.TypeParams().Len(); i++ {
				reference(v.TypeParams().At(i))
			}
		case *types.Tuple:
			for i := 0; i < v.Len(); i++ {
				reference(v.At(i).Type())
			}
		case *types.Struct:
			for i := 0; i < v.NumFields(); i++ {
				if v.Field(i).Exported() {
					reference(v.Field(i).Type())
				}
			}
		case *types.Interface:
			for i := 0; i < v.NumMethods(); i++ {
				if v.Method(i).Exported() {
					reference(v.Method(i).Type())
				}
			}
			for i := 0; i < v.NumEmbeddeds(); i++ {
				reference(v.EmbeddedType(i))
			}
		case *types.TypeParam:
			reference(v.Constraint())
		case *types.Union:
			for i := 0; i < v.Len(); i++ {
				reference(v.Term(i).Type())
			}
		}
	}
	scope := p.Types.Scope()
	for _, name := range scope.Names() {
		o := scope.Lookup(name)
		if !o.Exported() {
			continue
		}
		location(name, o)
		reference(o.Type())
		tn, ok := o.(*types.TypeName)
		if !ok || tn.IsAlias() {
			continue
		}
		typ, ok := tn.Type().(*types.Named)
		if !ok {
			continue
		}
		reference(typ.Underlying())
		for i := 0; i < typ.TypeParams().Len(); i++ {
			reference(typ.TypeParams().At(i))
		}
		if s, ok := typ.Underlying().(*types.Struct); ok {
			for i := 0; i < s.NumFields(); i++ {
				location(name+"."+s.Field(i).Name(), s.Field(i))
			}
		}
		if it, ok := typ.Underlying().(*types.Interface); ok {
			for i := 0; i < it.NumMethods(); i++ {
				m := it.Method(i)
				location(name+"."+m.Name(), m)
			}
		} else {
			for i := 0; i < typ.NumMethods(); i++ {
				m := typ.Method(i)
				if m.Exported() {
					location(name+"."+m.Name(), m)
					reference(m.Type())
				}
			}
		}
	}
	sort.Slice(info.Types, func(i, j int) bool {
		a, b := info.Types[i], info.Types[j]
		if a.Path != b.Path {
			return a.Path < b.Path
		}
		return a.Name < b.Name
	})
	sort.Slice(info.Sources, func(i, j int) bool { return info.Sources[i].Name < info.Sources[j].Name })
	// A comment, convention or function name is not a non-null contract.
	// Only propagate the fact from a single unconditional allocation.
	allocations := map[string]bool{}
	for _, file := range p.Syntax {
		for _, decl := range file.Decls {
			fn, ok := decl.(*ast.FuncDecl)
			if !ok || fn.Recv != nil || !fn.Name.IsExported() || fn.Body == nil || len(fn.Body.List) != 1 || fn.Type.Results == nil || fn.Type.Results.NumFields() != 1 {
				continue
			}
			ret, ok := fn.Body.List[0].(*ast.ReturnStmt)
			if !ok || len(ret.Results) != 1 {
				continue
			}
			switch x := ast.Unparen(ret.Results[0]).(type) {
			case *ast.UnaryExpr:
				// &*p is not an allocation.
				_, literal := ast.Unparen(x.X).(*ast.CompositeLit)
				allocations[fn.Name.Name] = x.Op == token.AND && literal
			case *ast.FuncLit:
				allocations[fn.Name.Name] = true
			case *ast.CallExpr:
				if id, ok := x.Fun.(*ast.Ident); ok && p.TypesInfo != nil {
					b, ok := p.TypesInfo.Uses[id].(*types.Builtin)
					allocations[fn.Name.Name] = ok && (b.Name() == "new" || b.Name() == "make")
				}
			}
		}
	}
	for i := range info.Sources {
		info.Sources[i].NonNil = allocations[info.Sources[i].Name]
	}
	return info
}

func exportedMethods(t types.Type) []string {
	methods := types.NewMethodSet(t)
	var names []string
	for i := 0; i < methods.Len(); i++ {
		if o := methods.At(i).Obj(); o.Exported() {
			names = append(names, o.Name())
		}
	}
	sort.Strings(names)
	return names
}

func addLocation(info *model.NativeInfo, p *packages.Package, name string, o types.Object) {
	if !o.Exported() {
		return
	}
	at := p.Fset.PositionFor(o.Pos(), false)
	if !at.IsValid() {
		return
	}
	signature := types.ObjectString(o, func(pkg *types.Package) string {
		if pkg == p.Types {
			return ""
		}
		return pkg.Path()
	})
	info.Sources = append(info.Sources, model.Source{Name: name, File: at.Filename, Line: at.Line, Column: at.Column, Signature: signature})
}

// Look through embedded values and arrays only. A pointer to a lock is
// itself safe to copy. Include unexported fields absent from the public API.
func containsLock(t types.Type, seen map[types.Type]bool) bool {
	t = types.Unalias(t)
	if seen[t] {
		return false
	}
	seen[t] = true
	if named, ok := t.(*types.Named); ok {
		obj := named.Obj()
		if obj.Pkg() != nil && (obj.Pkg().Path() == "sync" || obj.Pkg().Path() == "sync/atomic") {
			switch obj.Name() {
			case "noCopy", "Mutex", "RWMutex", "Once", "Cond", "WaitGroup", "Map", "Pool", "Value":
				return true
			}
		}
		if obj.Name() == "noCopy" && types.NewMethodSet(types.NewPointer(named)).Lookup(nil, "Lock") != nil {
			return true
		}
	}
	switch u := t.Underlying().(type) {
	case *types.Array:
		return containsLock(u.Elem(), seen)
	case *types.Struct:
		for i := 0; i < u.NumFields(); i++ {
			if containsLock(u.Field(i).Type(), seen) {
				return true
			}
		}
	}
	return false
}

func nativeFact(obj *types.TypeName, full bool) model.TypeInfo {
	fact := model.TypeInfo{Path: obj.Pkg().Path(), Name: obj.Name(), Comparable: types.Comparable(obj.Type()), Kind: "named"}
	switch obj.Type().Underlying().(type) {
	case *types.Struct:
		fact.Kind = "struct"
		fact.NoCopy = containsLock(obj.Type(), map[types.Type]bool{})
	case *types.Interface:
		fact.Kind = "interface"
	case *types.Array:
		fact.Kind = "array"
	case *types.Slice:
		fact.Kind = "slice"
	case *types.Map:
		fact.Kind = "map"
	case *types.Signature:
		fact.Kind = "func"
	}
	if full {
		fact.ValueMethods = exportedMethods(obj.Type())
		fact.PointerMethods = exportedMethods(types.NewPointer(obj.Type()))
	}

	return fact
}
