// Package projection lets the Kotlin AmiGo use the ordinary signature model
// for callables in the package it is currently compiling.
package projection

import (
	"encoding/json"
	"go/ast"
	"go/token"
	"go/types"

	"github.com/evil-kt/kgo/bind/internal/walk"
	"golang.org/x/tools/go/packages"
)

// Local reads the selected declarations, never their bodies. Importing the
// current package with go list here would require the Kotlin output first.
func Local(path, name, kotlin string, fset *token.FileSet, files []*ast.File, provided map[string]bool) ([]byte, error) {
	found := false
	for _, file := range files {
		for _, decl := range file.Decls {
			// Only inspect declaration types. Functions returning ordinary
			// scalars or arrays stay on the existing lightweight path.
			switch d := decl.(type) {
			case *ast.GenDecl:
				for _, spec := range d.Specs {
					if t, ok := spec.(*ast.TypeSpec); ok {
						switch t.Type.(type) {
						case *ast.FuncType, *ast.InterfaceType:
							found = true
						}
					}
				}
			case *ast.FuncDecl:
				ast.Inspect(d.Type, func(n ast.Node) bool {
					if i, ok := n.(*ast.InterfaceType); ok && i.Methods.NumFields() != 0 {
						found = true
					}
					return !found
				})
			}
			if found {
				break
			}
		}
	}
	if !found {
		return nil, nil
	}
	// Errors in as-yet uninjected declarations are expected. The walk
	// admits only complete, independently resolved signatures. The real
	// compiler still checks every source file after injection.
	config := types.Config{IgnoreFuncBodies: true, DisableUnusedImportCheck: true, Error: func(error) {}}
	checked, _ := config.Check(path, fset, files, nil)
	if checked == nil {
		return nil, nil
	}
	pkg := &packages.Package{PkgPath: path, Name: name, Types: checked, Fset: fset}
	model := walk.LocalCallables(pkg, kotlin, provided)
	if model == nil {
		return nil, nil
	}
	return json.Marshal(model)
}
