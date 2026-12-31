// Package planning for the Kotlin AmiGo.
// The graph is based on Go imports AFTER Kotlin lowering, including imports
// introduced by the Kotlin backend and by the Go declaration projections.
package main

import (
	"crypto/sha256"
	"fmt"
	"github.com/IceCream-QAQ/MixGo/goform"
	"github.com/IceCream-QAQ/MixGo/protocol"
	"go/ast"
	"go/parser"
	"go/token"
	"os"
	"path/filepath"
	"slices"
	"sort"
	"strconv"
	"strings"

	"golang.org/x/tools/go/ast/astutil"
)

type mixFile struct {
	name      string
	fromKT    bool
	tree      *ast.File
	deps      []string
	immutable map[string]bool
}
type mixPlan struct {
	fset               *token.FileSet
	units              map[string]*kotlinUnit
	root, module, temp string
	overlay            map[string]string
}

func testUnit(path string) (bool, error) {
	if strings.HasSuffix(path, "_test.bir") {
		return true, nil
	}
	_, err := os.Stat(path + ".test")
	if os.IsNotExist(err) {
		return false, nil
	}
	return err == nil, err
}

func (m *mixPlan) read(u *kotlinUnit, p string, kt bool) error {
	var tree *ast.File
	var err error
	if kt {
		var data []byte
		data, err = os.ReadFile(p)
		if err == nil {
			tree, err = goform.Read(m.fset, data)
		}
		if err == nil {
			bindGenerated(m.fset, tree)
		}
	} else {
		tree, err = parseGo(m.fset, p, parser.ParseComments)
	}
	if err != nil {
		return err
	}
	if tree.Name.Name != u.name {
		return fmt.Errorf("%s: mismatched package name %s", p, tree.Name.Name)
	}
	f := &mixFile{name: p, fromKT: kt, tree: tree}
	for _, imp := range tree.Imports {
		path, e := strconv.Unquote(imp.Path.Value)
		if e != nil {
			return e
		}
		f.deps = append(f.deps, path)
	}
	if kt {
		if data, err := os.ReadFile(p + ".vals"); err == nil {
			f.immutable = map[string]bool{}
			for _, name := range strings.Fields(string(data)) {
				f.immutable[name] = true
			}
		} else if !os.IsNotExist(err) {
			return err
		}
		test, err := testUnit(p)
		if err != nil {
			return err
		}
		if test {
			if loadTests() {
				u.tests = append(u.tests, f)
			}
			return nil
		}
	}
	u.files = append(u.files, f)
	return nil
}

// Tarjan over module-local import paths. Components and symbols are emitted
// in stable order regardless of maps or the order of directory traversal.
func (m *mixPlan) components(units []*kotlinUnit) [][]*kotlinUnit {
	var result [][]*kotlinUnit
	var active []*kotlinUnit
	index, low := map[*kotlinUnit]int{}, map[*kotlinUnit]int{}
	on := map[*kotlinUnit]bool{}
	next := 0
	var visit func(*kotlinUnit)
	visit = func(u *kotlinUnit) {
		next++
		index[u] = next
		low[u] = next
		active = append(active, u)
		on[u] = true
		for _, file := range u.files {
			for _, dep := range file.deps {
				v := m.units[dep]
				if v == nil {
					continue
				}
				if index[v] == 0 {
					visit(v)
					low[u] = min(low[u], low[v])
				} else if on[v] {
					low[u] = min(low[u], index[v])
				}
			}
		}
		if low[u] != index[u] {
			return
		}
		var group []*kotlinUnit
		for {
			v := active[len(active)-1]
			active = active[:len(active)-1]
			on[v] = false
			group = append(group, v)
			if v == u {
				break
			}
		}
		sort.Slice(group, func(i, j int) bool { return group[i].path < group[j].path })
		result = append(result, group)
	}
	for _, u := range units {
		if index[u] == 0 {
			visit(u)
		}
	}
	return result
}

// An implementation and its facades may be in different authorized
// module roots. Bind every injection to its own longest matching root.
func (m *mixPlan) owner(path string) (string, string) {
	root, module := m.root, m.module
	if activePlan != nil {
		for _, job := range activePlan.Modules {
			if dest := job.target(); within(dest, path) && (!within(root, path) || len(dest) > len(root)) {
				root, module = dest, job.Path
			}
		}
	}
	return root, module
}

func (m *mixPlan) putTree(path string, t *ast.File) error { return m.emit(path, t, "") }
func (m *mixPlan) emit(path string, t *ast.File, original string) error {
	if _, used := m.overlay[path]; used {
		return fmt.Errorf("conflicting virtual tree %s", path)
	}
	if _, e := os.Lstat(path); !os.IsNotExist(e) {
		return fmt.Errorf("reserved filename %s", path)
	}
	if strings.HasSuffix(path, "_test.bir") && !slices.Contains(result.Requires, protocol.FeatureTests) {
		if !slices.Contains(request.Features, protocol.FeatureTests) {
			return fmt.Errorf("Kotlin tests require a MixGo host supporting %s", protocol.FeatureTests)
		}
		result.Requires = append(result.Requires, protocol.FeatureTests)
	}
	body, err := goform.WriteWithFeatures(m.fset, t, &result.Requires)
	if err != nil {
		return fmt.Errorf("packing %s: %w", path, err)
	}
	backing := filepath.Join(m.temp, fmt.Sprintf("plan_%05d.bir", len(result.Units)))
	if err := os.WriteFile(backing, body, 0600); err != nil {
		return err
	}
	root, module := m.owner(path)
	rel, err := filepath.Rel(root, path)
	if err != nil {
		return err
	}
	unit := protocol.Injection{Path: rel, Payload: filepath.Base(backing), SHA256: fmt.Sprintf("%x", sha256.Sum256(body))}
	if root != request.Root {
		if !slices.Contains(request.Features, protocol.FeatureModules) {
			return fmt.Errorf("multiple modules need a MixGo host supporting %s", protocol.FeatureModules)
		}
		if !slices.Contains(result.Requires, protocol.FeatureModules) {
			result.Requires = append(result.Requires, protocol.FeatureModules)
		}
		unit.Module = module
	}
	if original != "" {
		unit.Replaces, err = filepath.Rel(root, original)
		if err != nil {
			return err
		}
	}
	result.Units = append(result.Units, unit)
	m.overlay[path] = backing
	if os.Getenv("KGO_TRACE") == "1" {
		fmt.Fprintf(os.Stderr, "kgo: %s (%d bytes)\n", rel, len(body))
	}
	return nil
}

func planMixedPackages(root, module, temp string, units []*kotlinUnit) error {
	m := mixPlan{token.NewFileSet(), map[string]*kotlinUnit{}, root, module, temp, map[string]string{}}
	var local []*kotlinUnit
	for _, u := range units {
		if u.external {
			continue
		}
		local = append(local, u)
		m.units[u.path] = u
		if err := m.structHelpers(u); err != nil {
			return err
		}
		for _, p := range u.gofiles {
			if e := m.read(u, p, false); e != nil {
				return e
			}
		}
		if len(u.kt) == 0 {
			continue
		}
		entries, e := os.ReadDir(u.gen)
		if e != nil {
			return e
		}
		for _, d := range entries {
			if !strings.HasSuffix(d.Name(), ".bir") {
				continue
			}
			if e := m.read(u, filepath.Join(u.gen, d.Name()), true); e != nil {
				return e
			}
		}
	}
	for _, group := range m.components(local) {
		members := map[string]*kotlinUnit{}
		var paths []string
		for _, u := range group {
			members[u.path] = u
			paths = append(paths, u.path)
		}
		mixed := false
		for _, u := range group {
			for _, f := range u.files {
				if f.fromKT {
					for _, dep := range f.deps {
						if dep != u.path && members[dep] != nil {
							mixed = true
						}
					}
				}
			}
		}
		if len(group) > 1 && mixed {
			if err := m.collapse(group, members, paths); err != nil {
				return fmt.Errorf("cycle %v: %w", paths, err)
			}
			continue
		}
		// Native import cycles with no Kotlin edge are left to cmd/go.
		for _, u := range group {
			for _, f := range u.files {
				if !f.fromKT {
					if sourcePath(f.name) != f.name {
						for _, imp := range f.deps {
							if imp == "C" {
								return fmt.Errorf("cgo source overlays require a native build: %s", f.name)
							}
						}
						out := filepath.Join(u.dir, "zz_kgo_overlay_"+strings.TrimSuffix(filepath.Base(f.name), ".go")+".bir")
						if e := m.emit(out, f.tree, f.name); e != nil {
							return e
						}
					}
					continue
				}
				if err := rewriteEdges(m.fset, u, f, map[string]*kotlinUnit{u.path: u}, false); err != nil {
					return err
				}
				if err := m.putTree(filepath.Join(u.dir, "zz_kgo_"+filepath.Base(f.name)), f.tree); err != nil {
					return err
				}
			}
		}
	}
	// Keep test entry points in their original package. They exercise the
	// same production facade as Go tests, including for cyclic components.
	for _, u := range local {
		for _, f := range u.tests {
			if err := rewriteEdges(m.fset, u, f, map[string]*kotlinUnit{u.path: u}, false); err != nil {
				return err
			}
			name := filepath.Base(f.name)
			if !strings.HasSuffix(name, "_test.bir") {
				name = strings.TrimSuffix(name, ".bir") + "_annotated_test.bir"
			}
			if err := m.putTree(filepath.Join(u.dir, "zz_kgo_"+name), f.tree); err != nil {
				return err
			}
		}
	}
	return nil
}

func (m *mixPlan) collapse(group []*kotlinUnit, members map[string]*kotlinUnit, paths []string) error {
	id := fmt.Sprintf("kgoscc%x", sha256.Sum256([]byte(strings.Join(paths, "\x00"))))[:19]
	root, module := m.owner(group[0].dir)
	rel := "internal/" + id
	for _, u := range group[1:] {
		// Go prohibits importing another module's internal directory.
		if other, _ := m.owner(u.dir); other != root {
			rel = id
			break
		}
	}
	dir := filepath.Join(root, filepath.FromSlash(rel))
	if _, e := os.Stat(dir); !os.IsNotExist(e) {
		return fmt.Errorf("generated package conflicts with existing %s", dir)
	}
	impl := module + "/" + rel

	if os.Getenv("KGO_TRACE") == "1" {
		fmt.Fprintf(os.Stderr, "kotlin: SCC %v -> %s\n", paths, impl)
	}
	for i, u := range group {
		u.symbols = map[string]string{}
		for _, f := range u.files {
			for n := range f.tree.Scope.Objects {
				if n == "_" || n == "init" {
					continue
				}
				if u.symbols[n] != "" {
					return fmt.Errorf("duplicate package declaration %s.%s", u.path, n)
				}
				u.symbols[n] = fmt.Sprintf("Kgo%d_%s", i, n)
			}
		}
	}
	for i, u := range group {
		facadeCount := 0
		embedded := embeddedNames(m.fset, u)
		for j, f := range u.files {
			var original string
			if !f.fromKT {
				for _, cg := range f.tree.Comments {
					for _, c := range cg.List {
						// Build constraints were already evaluated for this exact target.
						if strings.HasPrefix(c.Text, "//go:build ") || strings.HasPrefix(c.Text, "//go:build\t") {
							continue
						}
						if strings.HasPrefix(c.Text, "//go:") {
							return fmt.Errorf("%s: Go directives in relocated code are unsupported", f.name)
						}
					}
				}
				original = f.name
			}
			for _, p := range f.deps {
				if p == "C" {
					return fmt.Errorf("cgo in %s is unsupported", f.name)
				}
			}
			// Rename before dropping qualifiers: this keeps local identifiers
			// distinct from symbols contributed by another member package.
			reverse := renameGlobals(u, f.tree, embedded)
			if err := rewriteEdges(m.fset, u, f, members, true); err != nil {
				return err
			}
			facade, err := forwarders(u, f.tree, reverse, impl, members, f.immutable)
			if err != nil {
				return fmt.Errorf("%s: %w", f.name, err)
			}
			// A replacement must be owned by the same module as its original.
			// Suppress a relocated Go file with its local forwarding unit.
			if facade == nil && original != "" {
				facade = facadeFile(u.name, "_", impl, f.tree.Package)
			}
			if facade != nil {
				if e := m.emit(filepath.Join(u.dir, fmt.Sprintf("zz_kgo_api_%03d.bir", j)), facade, original); e != nil {
					return e
				}
				facadeCount++
			}
			f.tree.Name.Name = id
			if e := m.emit(filepath.Join(dir, fmt.Sprintf("unit%03d_part%03d.bir", i, j)), f.tree, ""); e != nil {
				return e
			}
		}
		if facadeCount == 0 {
			src := facadeFile(u.name, "_", impl, u.files[0].tree.Package)
			if e := m.putTree(filepath.Join(u.dir, "zz_kgo_api.bir"), src); e != nil {
				return e
			}
		}
	}
	return nil
}

// The Go parser links local identifiers to their lexical declarations.
// Only file-scope declarations and unresolved package-level references may
// move. A selector's member, local shadow, method, and named field stay put.
func renameGlobals(u *kotlinUnit, t *ast.File, embedded map[*ast.Ident]string) map[string]string {
	reverse := map[string]string{}
	for n, q := range u.symbols {
		reverse[q] = n
	}
	unresolved := map[*ast.Ident]bool{}
	for _, id := range t.Unresolved {
		unresolved[id] = true
	}
	astutil.Apply(t, func(c *astutil.Cursor) bool {
		id, ok := c.Node().(*ast.Ident)
		if !ok {
			return true
		}
		if name := embedded[id]; name != "" {
			id.Name = name
			return true
		}
		q := u.symbols[id.Name]
		if q == "" {
			return true
		}
		if sel, ok := c.Parent().(*ast.SelectorExpr); ok && sel.Sel == id {
			return true
		}
		if pair, ok := c.Parent().(*ast.KeyValueExpr); ok && pair.Key == id && id.Obj == nil {
			return true
		}
		if (id.Obj != nil && t.Scope.Lookup(id.Name) == id.Obj) || (id.Obj == nil && unresolved[id]) {
			id.Name = q
		}
		return true
	}, nil)
	return reverse
}

// Remove an import only after converting its package-qualified references.
// For a single package this also removes synthetic self references to Go stubs.
func rewriteEdges(fs *token.FileSet, u *kotlinUnit, f *mixFile, members map[string]*kotlinUnit, merge bool) error {
	aliases := map[string]*kotlinUnit{}
	dot := map[string]string{}
	t := f.tree
	for _, imp := range append([]*ast.ImportSpec(nil), t.Imports...) {
		p, _ := strconv.Unquote(imp.Path.Value)
		v := members[p]
		if v == nil {
			continue
		}
		alias, explicit := v.name, ""
		if imp.Name != nil {
			alias = imp.Name.Name
			explicit = alias
		}
		if alias == "." {
			// Go's parser binds local variables but leaves imported identifiers
			// unresolved. Only the exported members of this component are ours.
			for name, renamed := range v.symbols {
				if !token.IsExported(name) {
					continue
				}
				if dot[name] != "" || u.symbols[name] != "" {
					return fmt.Errorf("%s: ambiguous dot import %s from %s", f.name, name, p)
				}
				dot[name] = renamed
			}
		} else if alias != "_" {
			aliases[alias] = v
			if f.fromKT && explicit == "" {
				aliases[filepath.Base(p)] = v
			}
		}
		if !astutil.DeleteNamedImport(fs, t, explicit, p) {
			return fmt.Errorf("cannot remove internal import %s from %s", p, f.name)
		}
	}
	if len(dot) > 0 {
		for _, id := range t.Unresolved {
			if name := dot[id.Name]; id.Obj == nil && name != "" {
				id.Name = name
			}
		}
	}
	if len(aliases) == 0 {
		return nil
	}
	var err error
	astutil.Apply(t, func(c *astutil.Cursor) bool {
		s, ok := c.Node().(*ast.SelectorExpr)
		if !ok || err != nil {
			return true
		}
		id, ok := s.X.(*ast.Ident)
		if !ok || id.Obj != nil {
			return true
		}
		v := aliases[id.Name]
		if v == nil {
			return true
		}
		n := s.Sel.Name
		if u != v && !token.IsExported(n) {
			err = fmt.Errorf("%s: cannot access unexported %s.%s", u.path, v.path, n)
			return false
		}
		if merge {
			n = v.symbols[n]
			if n == "" {
				err = fmt.Errorf("%s: unresolved internal reference %s.%s", u.path, v.path, s.Sel.Name)
				return false
			}
		}
		c.Replace(&ast.Ident{NamePos: id.Pos(), Name: n})
		return false
	}, nil)
	return err
}

// Facades, like all other compiler-generated code, stay in the AST.
func facadeFile(name, alias, path string, p token.Pos) *ast.File {
	t := &ast.File{Name: &ast.Ident{Name: name, NamePos: p}, Package: p, FileStart: p, FileEnd: p}
	addFacadeImport(t, alias, path)
	return t
}
func addFacadeImport(t *ast.File, alias, path string) {
	p := t.Package
	imp := &ast.ImportSpec{Name: &ast.Ident{Name: alias, NamePos: p}, Path: &ast.BasicLit{Kind: token.STRING, ValuePos: p, Value: strconv.Quote(path)}}
	t.Imports = append(t.Imports, imp)
	t.Decls = append(t.Decls, &ast.GenDecl{TokPos: p, Tok: token.IMPORT, Specs: []ast.Spec{imp}})
}
func forwarders(u *kotlinUnit, t *ast.File, reverse map[string]string, impl string, members map[string]*kotlinUnit, immutable map[string]bool) (*ast.File, error) {
	p := t.Package
	all := map[string]bool{}
	for _, v := range members {
		for _, q := range v.symbols {
			all[q] = true
		}
	}
	needed := map[string]bool{}
	id := func(n string) *ast.Ident { return &ast.Ident{Name: n, NamePos: p} }
	// The implementation import must not be shadowed by a type parameter
	// or collide with an import used by a constraint.
	occupied := map[string]bool{}
	ast.Inspect(t, func(n ast.Node) bool {
		if x, ok := n.(*ast.Ident); ok {
			occupied[x.Name] = true
		}
		return true
	})
	for _, name := range reverse {
		occupied[name] = true
	}
	fresh := func(base string) string {
		for occupied[base] {
			base += "_"
		}
		return base
	}
	owner := fresh("kgoimpl")
	ref := func(n string) ast.Expr { return &ast.SelectorExpr{X: id(owner), Sel: id(n)} }
	clone := func(e ast.Expr) (ast.Expr, error) {
		x, err := goform.CopyExpr(e)
		if err != nil {
			return nil, err
		}
		x = astutil.Apply(x, func(c *astutil.Cursor) bool {
			switch n := c.Node().(type) {
			case *ast.SelectorExpr:
				if z, ok := n.X.(*ast.Ident); ok {
					needed[z.Name] = true
				}
				return false
			case *ast.Ident:
				if all[n.Name] {
					c.Replace(ref(n.Name))
					return false
				}
			}
			return true
		}, nil).(ast.Expr)
		return x, nil
	}
	// Forward each type argument explicitly, including result-only type
	// parameters that Go cannot infer from the value parameters. Reuse
	// the original constraints, remapping names in the collapsed packages.
	parameterize := func(name string, params *ast.FieldList) (*ast.FieldList, ast.Expr, error) {
		target := ref(name)
		if params == nil || len(params.List) == 0 {
			return nil, target, nil
		}
		list := &ast.FieldList{Opening: p, Closing: p}
		var args []ast.Expr
		for _, f := range params.List {
			constraint, err := clone(f.Type)
			if err != nil {
				return nil, nil, err
			}
			field := &ast.Field{Type: constraint}
			for _, n := range f.Names {
				param := n.Name
				if param == "_" {
					param = fresh(fmt.Sprintf("kgoType%d", len(args)))
				}
				field.Names = append(field.Names, id(param))
				args = append(args, id(param))
			}
			list.List = append(list.List, field)
		}
		switch len(args) {
		case 0:
			return nil, nil, fmt.Errorf("empty type parameter list on %s", name)
		case 1:
			target = &ast.IndexExpr{X: target, Lbrack: p, Index: args[0], Rbrack: p}
		default:
			target = &ast.IndexListExpr{X: target, Lbrack: p, Indices: args, Rbrack: p}
		}
		return list, target, nil
	}
	var ds []ast.Decl
	for _, decl := range t.Decls {
		switch d := decl.(type) {
		case *ast.GenDecl:
			for _, sp := range d.Specs {
				switch s := sp.(type) {
				case *ast.TypeSpec:
					params, target, err := parameterize(s.Name.Name, s.TypeParams)
					if err != nil {
						return nil, err
					}
					spec := &ast.TypeSpec{Name: id(reverse[s.Name.Name]), TypeParams: params, Assign: p, Type: target}
					ds = append(ds, &ast.GenDecl{Tok: token.TYPE, TokPos: p, Specs: []ast.Spec{spec}})
				case *ast.ValueSpec:
					for _, nm := range s.Names {
						n := reverse[nm.Name]
						if n == "" {
							continue
						}
						if d.Tok == token.VAR && !immutable[n] {
							if token.IsExported(n) {
								return nil, fmt.Errorf("shared mutable variable %s needs an accessor", n)
							}
							continue
						}
						spec := &ast.ValueSpec{Names: []*ast.Ident{id(n)}, Values: []ast.Expr{ref(nm.Name)}}
						ds = append(ds, &ast.GenDecl{Tok: d.Tok, TokPos: p, Specs: []ast.Spec{spec}})
					}
				}
			}
		case *ast.FuncDecl:
			if d.Recv != nil || d.Name.Name == "init" || d.Name.Name == "_" {
				continue
			}
			name := reverse[d.Name.Name]
			if name == "" {
				return nil, fmt.Errorf("unsupported facade for %s", d.Name.Name)
			}
			params, target, err := parameterize(d.Name.Name, d.Type.TypeParams)
			if err != nil {
				return nil, err
			}
			ft := &ast.FuncType{Func: p, TypeParams: params, Params: &ast.FieldList{Opening: p, Closing: p}}
			call := &ast.CallExpr{Fun: target, Lparen: p, Rparen: p}
			for _, field := range d.Type.Params.List {
				typ, err := clone(field.Type)
				if err != nil {
					return nil, err
				}
				if _, ok := field.Type.(*ast.Ellipsis); ok {
					call.Ellipsis = p
				}
				for i := 0; i < max(1, len(field.Names)); i++ {
					pname := fresh(fmt.Sprintf("p%d", len(call.Args)))
					ft.Params.List = append(ft.Params.List, &ast.Field{Names: []*ast.Ident{id(pname)}, Type: typ})
					call.Args = append(call.Args, id(pname))
				}
			}
			var st ast.Stmt = &ast.ExprStmt{X: call}
			if d.Type.Results != nil && len(d.Type.Results.List) > 0 {
				ft.Results = &ast.FieldList{Opening: p, Closing: p}
				for _, field := range d.Type.Results.List {
					typ, err := clone(field.Type)
					if err != nil {
						return nil, err
					}
					for i := 0; i < max(1, len(field.Names)); i++ {
						ft.Results.List = append(ft.Results.List, &ast.Field{Type: typ})
					}
				}
				st = &ast.ReturnStmt{Return: p, Results: []ast.Expr{call}}
			}
			ds = append(ds, &ast.FuncDecl{Name: id(name), Type: ft, Body: &ast.BlockStmt{Lbrace: p, List: []ast.Stmt{st}, Rbrace: p}})
		}
	}
	if len(ds) == 0 {
		return nil, nil
	}
	out := facadeFile(u.name, owner, impl, p)
	for _, im := range t.Imports {
		path, _ := strconv.Unquote(im.Path.Value)
		n := filepath.Base(path)
		if im.Name != nil {
			n = im.Name.Name
		}
		if needed[n] {
			addFacadeImport(out, n, path)
		}
	}
	out.Decls = append(out.Decls, ds...)
	return out, nil
}
