// Local Go structs -> real Kotlin value-class declarations for K2.
// These declarations are compiler inputs only. The runtime type stays Go's.
package main

import (
	_ "embed"
	"encoding/json"
	"fmt"
	"go/ast"

	"go/token"
	"golang.org/x/mod/modfile"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"unicode"
	"unicode/utf8"
)

//go:embed platform.kt.txt
var goStructMarker string

type structField struct {
	name, prop, kotlin string
	typ                ast.Expr
}

func (f structField) isInt32() bool {
	id, ok := f.typ.(*ast.Ident)
	return ok && id.Name == "int32"
}

// Copy the type nodes to the synthetic file. Native slice headers and
// their elements need real Go type expressions, not identifiers such
// as "[][]string". Only shapes accepted by nativeShape reach this point.
func fieldType(expr ast.Expr, p token.Pos) ast.Expr {
	switch t := expr.(type) {
	case *ast.Ident:
		return &ast.Ident{Name: t.Name, NamePos: p}
	case *ast.ArrayType:
		return &ast.ArrayType{Lbrack: p, Elt: fieldType(t.Elt, p)}
	case *ast.StarExpr:
		return &ast.StarExpr{Star: p, X: fieldType(t.X, p)}
	case *ast.MapType:
		return &ast.MapType{Map: p, Key: fieldType(t.Key, p), Value: fieldType(t.Value, p)}
	}
	panic("unprojected Go field type")
}

type structProjection struct {
	name   string
	fields []structField
}

func propertyName(s string) string {
	r, n := utf8.DecodeRuneInString(s)
	return string(unicode.ToLower(r)) + s[n:]
}
func projectStructs(u *kotlinUnit, files []*ast.File, out *strings.Builder) error {

	specs := map[string]*ast.StructType{}
	containers := map[string]ast.Expr{}
	slices := map[string]bool{}
	for _, file := range files {
		for _, decl := range file.Decls {
			g, ok := decl.(*ast.GenDecl)
			if !ok || g.Tok != token.TYPE {
				continue
			}
			for _, item := range g.Specs {
				def := item.(*ast.TypeSpec)
				if !def.Name.IsExported() || def.Assign.IsValid() || def.TypeParams != nil {
					continue
				}
				switch t := def.Type.(type) {
				case *ast.StructType:
					specs[def.Name.Name] = t
				case *ast.ArrayType:
					if t.Len == nil {
						containers[def.Name.Name] = t.Elt
						slices[def.Name.Name] = true
					}
				case *ast.MapType:
					if id, ok := t.Key.(*ast.Ident); ok && id.Name == "int" {
						containers[def.Name.Name] = t.Value
					}
				}
			}
		}
	}
	// Only expose complete signatures. Unexported data survives every update.
	valid := map[string]*structProjection{}
	scope := &kotlinUnit{bound: map[string]bool{}}
	for name := range specs {
		scope.bound[name] = true
	}
	for name, t := range specs {
		st := &structProjection{name: name}
		seen := map[string]bool{}
		good := true
		for _, f := range t.Fields.List {
			if len(f.Names) == 0 {
				good = false
				break
			}
			for _, id := range f.Names {
				if !id.IsExported() {
					continue
				}
				item := nativeShape(scope, f.Type)
				lower := propertyName(id.Name)
				field := structField{name: id.Name, prop: lower, typ: f.Type, kotlin: item.kotlin}
				if (!directShape(item) && !field.isInt32()) || seen[lower] {
					good = false
					break
				}
				seen[lower] = true
				st.fields = append(st.fields, field)
			}
		}
		if good && len(st.fields) > 0 {
			valid[name] = st
		}
	}
	for changed := true; changed; {
		changed = false
		for n, st := range valid {
			for _, f := range st.fields {
				ast.Inspect(f.typ, func(expr ast.Node) bool {
					if ref, ok := expr.(*ast.Ident); ok && specs[ref.Name] != nil && valid[ref.Name] == nil {
						delete(valid, n)
						changed = true
					}
					return true
				})
			}
		}
	}
	var names []string
	for n := range valid {
		names = append(names, n)
	}
	sort.Strings(names)
	for _, n := range names {
		u.bound[n] = true
	}
	for _, n := range names {
		s := valid[n]
		u.structs = append(u.structs, s)
		fmt.Fprintf(out, "\n@gokotlin.GoName(name = %q, pkg = %q, recv = \"value\")\n", n, u.path)
		fmt.Fprintf(out, "value class %s(", n)
		var args []string
		for i, f := range s.fields {
			if i > 0 {
				out.WriteString(", ")
			}
			fmt.Fprintf(out, "private val storage%d: %s", i, f.kotlin)
			args = append(args, fmt.Sprintf("v%d: %s", i, f.kotlin))
		}
		out.WriteString(") : kotlin.go.GoStruct {\n")
		for i, f := range s.fields {
			fmt.Fprintf(out, "    var %s%s%s: %s\n        get() = storage%d\n        set(value) = error(\"Kotlin/Go write-back required\")\n", "\x60", f.prop, "\x60", f.kotlin, i)
		}
		for _, file := range files {
			for _, decl := range file.Decls {
				if method, ok := decl.(*ast.FuncDecl); ok && method.Recv != nil {
					if sig := kotlinSignature(method, u, n); sig != "" {
						fmt.Fprintf(out, "    %s\n", strings.ReplaceAll(strings.TrimSpace(sig), "\n", "\n    "))
					}
				}
			}
		}
		out.WriteString("}\n")
		// Intrinsics are private to the generated file. No magic applies to
		// look-alike accessors written by clients.
		fmt.Fprintf(out, "@gokotlin.internal.GoIntrinsic(\"\x60%s\x60.KgoMake_%s($*)\")\nprivate fun kgoMake_%s(%s): %s\n", u.path, n, n, strings.Join(args, ", "), n)
		for _, f := range s.fields {
			expr := "\\$0." + f.name
			if f.isInt32() {
				expr = "int(" + expr + ")"
			}
			fmt.Fprintf(out, "@gokotlin.internal.GoIntrinsic(\"%s\")\nprivate fun kgoRead_%s_%s(obj: %s): %s\n", expr, n, f.prop, n, f.kotlin)
			fmt.Fprintf(out, "@gokotlin.internal.GoIntrinsic(\"\x60%s\x60.KgoPut_%s_%s($*)\")\nprivate fun kgoPut_%s_%s(obj: %s, v: %s): %s\n", u.path, n, f.prop, n, f.prop, n, f.kotlin, n)
		}
	}
	names = nil
	for n, t := range containers {
		if slices[n] {
			if nativeElement(u, t) != "" {
				names = append(names, n)
			}
		} else if id, ok := t.(*ast.Ident); ok && valid[id.Name] != nil {
			names = append(names, n)
		}
	}
	sort.Strings(names)
	for _, name := range names {
		u.bound[name] = true
		e := nativeElement(u, containers[name])
		fmt.Fprintf(out, "\n@gokotlin.GoName(name = %q, pkg = %q, recv = \"value\")\nexternal class %s {\n", name, u.path, name)
		fmt.Fprintf(out, "    @gokotlin.internal.GoIntrinsic(\"\\$0[\\$1]\")\n    operator fun get(i: Int): %s\n", e)
		fmt.Fprintf(out, "    @gokotlin.internal.GoIntrinsic(\"\\$2\", into = \"\\$0[\\$1]\")\n    operator fun set(i: Int, v: %s)\n", e)
		if slices[name] {
			fmt.Fprintf(out, "    @gokotlin.GoName(recv = \"range\")\n    operator fun iterator(): Iterator<%s>\n", e)
			fmt.Fprintf(out, "    @gokotlin.internal.GoIntrinsic(\"%sNativeSliceView(\\$0)\")\n    fun asGoSlice(): kotlin.go.GoSlice<%s>\n", runtimeRef, e)
			out.WriteString("    @get:gokotlin.internal.GoIntrinsic(\"len(\\$0)\")\n    val size: Int\n")
			out.WriteString("    @get:gokotlin.internal.GoIntrinsic(\"cap(\\$0)\")\n    val capacity: Int\n")
			out.WriteString("    @get:gokotlin.internal.GoIntrinsic(\"\\$0 == nil\")\n    val isNil: Boolean\n")
			for _, file := range files {
				for _, decl := range file.Decls {
					if method, ok := decl.(*ast.FuncDecl); ok && method.Recv != nil {
						out.WriteString(kotlinSignature(method, u, name))
					}
				}
			}
		}
		out.WriteString("}\n")
	}
	return nil
}

// Emit constructors and functional updates directly as AST. Calling by value
// preserves other fields, including fields that weren't exported into Kotlin.
func (m *mixPlan) structHelpers(u *kotlinUnit) error {
	if len(u.structs) == 0 {
		return nil
	}
	file := m.fset.AddFile(u.gofiles[0], -1, 2)
	p := file.Pos(0)
	id := func(s string) *ast.Ident { return &ast.Ident{Name: s, NamePos: p} }
	param := func(n string, typ ast.Expr) *ast.Field {
		return &ast.Field{Names: []*ast.Ident{id(n)}, Type: fieldType(typ, p)}
	}
	out := &ast.File{Name: id(u.name), Package: p, FileStart: p, FileEnd: file.Pos(2)}
	for _, s := range u.structs {
		add := func(n string, args []*ast.Field, stmts ...ast.Stmt) {
			sig := &ast.FuncType{Func: p, Params: &ast.FieldList{Opening: p, List: args, Closing: p}, Results: &ast.FieldList{List: []*ast.Field{{Type: id(s.name)}}}}
			out.Decls = append(out.Decls, &ast.FuncDecl{Name: id(n), Type: sig, Body: &ast.BlockStmt{Lbrace: p, List: stmts, Rbrace: file.Pos(1)}})
		}
		var args []*ast.Field
		lit := &ast.CompositeLit{Type: id(s.name), Lbrace: p, Rbrace: p}
		for i, f := range s.fields {
			typ := f.typ
			if f.isInt32() {
				typ = id("int")
			}
			conv := func(v ast.Expr) ast.Expr {
				if f.isInt32() {
					return &ast.CallExpr{Fun: id("int32"), Lparen: p, Args: []ast.Expr{v}, Rparen: p}
				}
				return v
			}
			n := fmt.Sprintf("v%d", i)
			args = append(args, param(n, typ))
			lit.Elts = append(lit.Elts, &ast.KeyValueExpr{Key: id(f.name), Colon: p, Value: conv(id(n))})
			assign := &ast.AssignStmt{Lhs: []ast.Expr{&ast.SelectorExpr{X: id("obj"), Sel: id(f.name)}}, TokPos: p, Tok: token.ASSIGN, Rhs: []ast.Expr{conv(id("v"))}}
			add("KgoPut_"+s.name+"_"+f.prop, []*ast.Field{param("obj", id(s.name)), param("v", typ)}, assign, &ast.ReturnStmt{Return: p, Results: []ast.Expr{id("obj")}})
		}
		add("KgoMake_"+s.name, args, &ast.ReturnStmt{Return: p, Results: []ast.Expr{lit}})
	}
	// Resolve before the SCC pass. Helpers have to move together with
	// their native types, including when only Kotlin code refers to them.
	bindGenerated(m.fset, out)
	u.files = append(u.files, &mixFile{name: "structs.bir", fromKT: true, tree: out})
	return nil
}

// Emit using exactly the same scanner and stubs as compilation. This runs
// even while the Kotlin source is incomplete, without K2 analysis.
func printKotlinBindings(modelOnly bool) error {
	root, e := kotlinRoot()
	if e != nil {
		return e
	}
	if root == "" {
		return fmt.Errorf("no go.mod found")
	}
	mod, e := os.ReadFile(filepath.Join(root, "go.mod"))
	if e != nil {
		return e
	}
	module := modfile.ModulePath(mod)
	if module == "" {
		return fmt.Errorf("invalid go.mod")
	}
	units, e := kotlinPackages(root, module)
	if e != nil {
		return e
	}
	if modelOnly {
		models := map[string]json.RawMessage{}
		for _, u := range units {
			if len(u.model) > 0 {
				models[u.path] = json.RawMessage(u.model)
			}
		}
		return json.NewEncoder(os.Stdout).Encode(models)
	}
	snapshot, err := bindingHeaders(units)
	if err != nil {
		return err
	}
	return json.NewEncoder(os.Stdout).Encode(snapshot)
}

func bindingHeaders(units []*kotlinUnit) (map[string]string, error) {
	snapshot := map[string]string{"GoStruct.kt": goStructMarker}
	for i, u := range units {
		data, e := kotlinStubs(u)
		if e != nil {
			return nil, e
		}
		snapshot[fmt.Sprintf("GoDecls%d.kt", i)] = string(data)
		for _, header := range u.headers {
			snapshot[fmt.Sprintf("dependencies/%d/%s", i, header.name)] = string(header.data)
		}
	}
	if err := renderBindings(units, snapshot); err != nil {
		return nil, err
	}
	return snapshot, nil
}
