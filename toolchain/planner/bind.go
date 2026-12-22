package main

import (
	"go/ast"
	"go/token"
	"go/types"
)

// Only lexical bindings are needed for renaming during cycle collapse.
// Generated units do not come from the source parser. Resolve their local
// names with the public checker, deliberately leaving foreign packages and
// sibling files unresolved. Authoritative type checking follows injection.
func bindGenerated(fs *token.FileSet, file *ast.File) {
	info := &types.Info{Defs: map[*ast.Ident]types.Object{}, Uses: map[*ast.Ident]types.Object{}}
	config := types.Config{Error: func(error) {}, DisableUnusedImportCheck: true}
	pkg, _ := config.Check("generated", fs, []*ast.File{file}, info)
	file.Scope = ast.NewScope(nil)
	if pkg != nil {
		for _, n := range pkg.Scope().Names() {
			file.Scope.Insert(ast.NewObj(ast.Var, n))
		}
	}
	ast.Inspect(file, func(x ast.Node) bool {
		id, ok := x.(*ast.Ident)
		if !ok {
			return true
		}
		obj := info.Defs[id]
		if obj == nil {
			obj = info.Uses[id]
		}
		if _, isImport := obj.(*types.PkgName); isImport {
			return true
		}
		switch {
		case obj == nil:
			file.Unresolved = append(file.Unresolved, id)
		case pkg != nil && obj.Parent() == pkg.Scope():
			id.Obj = file.Scope.Lookup(id.Name)
		default:
			id.Obj = ast.NewObj(ast.Var, id.Name)
		}
		return true
	})
}

// In an embedded field "struct { Base }", Base declares a field and uses
// a type. Renaming the type also changes the field's implicit name. Resolve
// this unit together before the SCC rewrite: the base class can be in a
// sibling file. An unrelated, explicitly named field must stay untouched.
func embeddedNames(fs *token.FileSet, u *kotlinUnit) map[*ast.Ident]string {
	var files []*ast.File
	var hasEmbedding bool
	for _, f := range u.files {
		files = append(files, f.tree)
		if !hasEmbedding {
			ast.Inspect(f.tree, func(n ast.Node) bool {
				if s, ok := n.(*ast.StructType); ok {
					for _, field := range s.Fields.List {
						if len(field.Names) == 0 {
							hasEmbedding = true
							return false
						}
					}
				}
				return !hasEmbedding
			})
		}
	}
	if !hasEmbedding {
		return nil
	}

	info := &types.Info{Defs: map[*ast.Ident]types.Object{}, Uses: map[*ast.Ident]types.Object{}}
	config := types.Config{Error: func(error) {}, DisableUnusedImportCheck: true}
	pkg, _ := config.Check(u.path, fs, files, info)
	if pkg == nil {
		return nil
	}
	fields := make(map[*types.Var]string)
	names := make(map[*ast.Ident]string)
	for id, def := range info.Defs {
		field, ok := def.(*types.Var)
		if !ok || !field.Embedded() {
			continue
		}
		typ, ok := info.Uses[id].(*types.TypeName)
		if !ok || typ.Parent() != pkg.Scope() {
			continue
		}
		if renamed := u.symbols[typ.Name()]; renamed != "" {
			fields[field.Origin()] = renamed
			names[id] = renamed
		}
	}
	for id, obj := range info.Uses {
		if field, ok := obj.(*types.Var); ok && field.Embedded() {
			if renamed := fields[field.Origin()]; renamed != "" {
				names[id] = renamed
			}
		}
	}
	return names
}
