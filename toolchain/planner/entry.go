// Source discovery, projections and joint compilation live in this AmiGo.
package main

import (
	"fmt"
	"go/ast"
	"go/parser"
	"go/token"
	"io/fs"
	"os"
	"path/filepath"
	"sort"
	"strings"

	binding "github.com/evil-kt/kgo/bind/projection"
)

type kotlinUnit struct {
	exports              []*ast.FuncDecl
	external             bool
	stubs                []byte
	model                []byte
	qualifier            bool
	headers              []sourceAPI
	publish              bool
	structs              []*structProjection
	bound                map[string]bool
	dir, name, pkg, path string // physical directory, Go package name, Kotlin FQN, Go import path
	kt, gofiles, testGo  []string
	gen                  string
	files, tests         []*mixFile
	symbols              map[string]string
}

func kotlinRoot() (string, error) {
	dir, err := os.Getwd()
	if err != nil {
		return "", err
	}
	for {
		if st, e := os.Stat(filepath.Join(dir, "go.mod")); e == nil && st.Mode().IsRegular() {
			return dir, nil
		}
		up := filepath.Dir(dir)
		if up == dir {
			return "", nil
		}
		dir = up
	}
}

// Do not run go list to discover local packages: its dependency graph would
// be incomplete before Kotlin lowering, and may still contain source cycles.
func loadTests() bool {
	if activeJob != nil {
		return activeJob.Tests
	}
	switch request.Action {
	case "test", "vet", "list":
		return true
	default:
		return false
	}
}
func kotlinPackages(root, module string) ([]*kotlinUnit, error) {
	testGo := make(map[string][]string)
	byDir := make(map[string]*kotlinUnit)
	hasKotlin := false
	requested := map[string]bool{}
	err := sourceWalk(root, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		n := d.Name()
		if d.IsDir() {
			skip, err := skipModuleDir(root, path, d)
			if err != nil {
				return err
			}
			if skip {
				return filepath.SkipDir
			}
			return nil
		}
		if !d.Type().IsRegular() || strings.HasPrefix(n, ".") || strings.HasPrefix(n, "_") {
			return nil
		}
		isKT := strings.HasSuffix(n, ".kt")
		dir := filepath.Dir(path)
		var b []byte
		if isKT {
			if strings.HasSuffix(n, "_test.kt") && !loadTests() || sourcePath(path) == "" {
				return nil
			}
			b, err = sourceBytes(path)
			if err != nil {
				return err
			}
			ok, e := matchKotlin(targetContext, path, b)
			if e != nil || !ok {
				return e
			}
		}
		if !isKT {
			if !strings.HasSuffix(n, ".go") || strings.HasSuffix(n, "_test.go") && !loadTests() {
				return nil
			}
			ok, err := targetContext.MatchFile(dir, n)
			if err != nil {
				return err
			}
			if !ok {
				return nil
			}
			if strings.HasSuffix(n, "_test.go") {
				testGo[dir] = append(testGo[dir], path)
				return nil
			}
		}
		u := byDir[dir]
		if u == nil {
			rel, e := filepath.Rel(root, dir)
			if e != nil {
				return e
			}
			u = &kotlinUnit{dir: dir, path: module}
			if rel != "." {
				u.path += "/" + filepath.ToSlash(rel)
			}
			byDir[dir] = u
		}
		if !isKT {
			u.gofiles = append(u.gofiles, path)
			return nil
		}
		hasKotlin = true
		header, err := readHeader(b)
		if err != nil {
			return fmt.Errorf("%s: %w", path, err)
		}
		for _, ref := range header.imports {
			if s, ok := strings.CutPrefix(ref.path, "go."); ok {
				requested[s] = true
			}
		}
		pkg := header.pkg
		if pkg == "" && dir != root {
			return fmt.Errorf("%s: subdirectories need a Kotlin package declaration", path)
		}
		if len(u.kt) > 0 && u.pkg != pkg {
			return fmt.Errorf("%s: expected package %s", path, u.pkg)
		}
		u.pkg = pkg
		u.name = goPackageName(pkg)
		u.kt = append(u.kt, path)
		return nil
	})
	if err != nil || !hasKotlin {
		return nil, err
	}
	var units []*kotlinUnit
	for _, u := range byDir {
		if len(u.kt) == 0 {
			f, e := parseGo(token.NewFileSet(), u.gofiles[0], parser.PackageClauseOnly)
			if e != nil {
				return nil, e
			}
			u.name = f.Name.Name
			u.pkg = u.name
		}
		// Test helpers must never become production files or graph edges.
		for _, name := range u.kt {
			if strings.HasSuffix(name, "_test.kt") {
				u.testGo = testGo[u.dir]
				break
			}
		}
		units = append(units, u)
	}
	sort.Slice(units, func(i, j int) bool { return units[i].path < units[j].path })
	if err := attachExports(root, units); err != nil {
		return nil, err
	}
	for _, u := range units {
		if len(u.kt) > 0 && (len(u.gofiles) > 0 || len(u.testGo) > 0) {
			// Prepare any extra same-package callables also for kgobind -model.
			stubs, err := kotlinStubs(u)
			if err != nil {
				return nil, err
			}
			u.stubs = stubs
		}
	}
	external, err := externalUnits(root, requested)
	return append(units, external...), err
}

// Scalar types used by the local and external projection AmiGos.
// Match gokotlin's current ABI, including its Go int representation.
func kotlinScalar(x ast.Expr) string {
	if id, ok := x.(*ast.Ident); ok {
		switch id.Name {
		case "string":
			return "String"
		case "int", "int32":
			return "Int"
		case "int64":
			return "Long"
		case "bool":
			return "Boolean"
		case "float32":
			return "Float"
		case "float64":
			return "Double"
		case "complex64":
			return "kotlin.go.GoComplex64"
		case "complex128":
			return "kotlin.go.GoComplex128"
		}
	}
	return ""
}

// A private Go variable need not appear in the projected Kotlin API.
// Preserve collisions with compiler temporaries in the projection (and
// therefore in its existing cache key). Function bodies are immaterial.
func reserveInternalNames(b *strings.Builder, file *ast.File) {
	reserve := func(id *ast.Ident) {
		if strings.HasPrefix(id.Name, "__kgo") {
			fmt.Fprintln(b, "// kgo-reserve", id.Name)
		}
	}
	for _, decl := range file.Decls {
		switch d := decl.(type) {
		case *ast.FuncDecl:
			if d.Recv == nil {
				reserve(d.Name)
			}
		case *ast.GenDecl:
			for _, spec := range d.Specs {
				switch s := spec.(type) {
				case *ast.TypeSpec:
					reserve(s.Name)
				case *ast.ValueSpec:
					for _, n := range s.Names {
						reserve(n)
					}
				}
			}
		}
	}
}

func kotlinStubs(u *kotlinUnit) ([]byte, error) {
	if u.stubs != nil {
		return u.stubs, nil
	}
	if len(u.model) > 0 {
		// The JVM generator consumes the checked package model. Do not
		// build a second, divergent set of scalar declarations by syntax.
		return nil, nil
	}
	var b strings.Builder
	localSet := token.NewFileSet()
	var parsed []*ast.File
	b.WriteString("@file:Suppress(\"WRONG_MODIFIER_TARGET\", \"NON_ABSTRACT_FUNCTION_WITH_NO_BODY\", \"NON_MEMBER_FUNCTION_NO_BODY\")\n")
	if u.pkg != "" {
		fmt.Fprintf(&b, "package %s\n", u.pkg)
	}
	for _, path := range u.gofiles {
		file, err := parseGo(localSet, path, parser.SkipObjectResolution)
		if err != nil {
			return nil, err
		}
		if file.Name.Name != u.name {
			return nil, fmt.Errorf("%s: package %s does not match Kotlin package %s", path, file.Name.Name, u.name)
		}
		if !u.external {
			reserveInternalNames(&b, file)
		}
		parsed = append(parsed, file)
	}
	u.bound = map[string]bool{}
	if !u.external {
		if err := projectStructs(u, parsed, &b); err != nil {
			return nil, err
		}
	}
	for _, file := range parsed {
		for _, decl := range file.Decls {
			if f, ok := decl.(*ast.FuncDecl); ok {
				b.WriteString(kotlinSignature(f, u, ""))
			}
		}
	}
	// Only the signatures of ordinary same-package Go test helpers
	// enter a test compilation. Go owns the external package's namespace.
	for _, file := range u.testGo {
		tree, err := parseGo(localSet, file, parser.SkipObjectResolution)
		if err != nil {
			return nil, err
		}
		if tree.Name.Name != u.name {
			continue
		}
		reserveInternalNames(&b, tree)
		parsed = append(parsed, tree)
		for _, decl := range tree.Decls {
			if fn, ok := decl.(*ast.FuncDecl); ok && fn.Recv == nil {
				b.WriteString(kotlinSignature(fn, u, ""))
			}
		}
	}
	if !u.external && len(u.kt) > 0 {
		model, err := binding.Local(u.path, u.name, u.pkg, localSet, parsed, u.bound)
		if err != nil {
			return nil, err
		}
		u.model = model
	}
	for _, f := range u.exports {
		b.WriteString(kotlinSignature(f, u, ""))
	}
	return []byte(b.String()), nil
}

func compileUnits(root, dir string, units []*kotlinUnit, publish bool) error {
	lib := os.Getenv("KGO_ENGINE")
	if publish {
		if err := os.WriteFile(filepath.Join(dir, "publish"), nil, 0600); err != nil {
			return err
		}
	}
	marker := filepath.Join(dir, "GoStruct.kt")
	if err := os.WriteFile(marker, []byte(goStructMarker), 0600); err != nil {
		return err
	}
	jobs := []string{root, marker}
	known := map[string]string{}
	for i, u := range units {
		if p, ok := known[u.pkg]; ok {
			return fmt.Errorf("Kotlin package %q maps to both %s and %s; use unique, possibly dotted Kotlin names", u.pkg, p, u.path)
		}
		known[u.pkg] = u.path
		jobDir := filepath.Join(dir, fmt.Sprint(i))
		if err := os.Mkdir(jobDir, 0700); err != nil {
			return err
		}
		stub := filepath.Join(jobDir, fmt.Sprintf("GoDecls%d.kt", i))
		decls, e := kotlinStubs(u)
		if e != nil {
			return e
		}
		u.stubs = decls
		if err := os.WriteFile(stub, decls, 0600); err != nil {
			return err
		}
		if dst := os.Getenv("KGO_PRINT_PROJECTION"); dst == "1" {
			fmt.Fprintln(os.Stderr, string(decls))
		}
		if len(u.model) > 0 {
			if err := os.WriteFile(filepath.Join(jobDir, "model.json"), u.model, 0600); err != nil {
				return err
			}
			if u.qualifier {
				if err := os.WriteFile(filepath.Join(jobDir, "qualifier"), nil, 0600); err != nil {
					return err
				}
			}
		}
		u.gen = filepath.Join(jobDir, "gen")
		u.publish = publish
		if len(u.headers) > 0 {
			sub := filepath.Join(jobDir, "api")
			if err := os.Mkdir(sub, 0700); err != nil {
				return err
			}
			for _, f := range u.headers {
				if err := os.WriteFile(filepath.Join(sub, f.name), f.data, 0600); err != nil {
					return err
				}
			}
		}
		lines := []string{u.pkg, u.path, u.name, u.gen, stub}
		for _, source := range u.kt {
			lines = append(lines, sourcePath(source))
		}
		for _, line := range lines {
			if strings.ContainsAny(line, "\r\n") {
				return fmt.Errorf("line breaks in paths are unsupported")
			}
		}
		job := filepath.Join(jobDir, "compile.txt")
		if err := os.WriteFile(job, []byte(strings.Join(lines, "\n")+"\n"), 0600); err != nil {
			return err
		}
		jobs = append(jobs, job)
	}
	return compileKotlin(lib, units, jobs)
}
