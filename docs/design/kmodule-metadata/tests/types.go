//go:build ignore

// Run explicitly with go run tests/types.go from the design directory.
// No package imports are resolved outside the Go standard library.
package main

import (
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"fmt"
	"go/ast"
	"go/parser"
	"go/token"
	"go/types"
	"os"
	"runtime"
)

const sample = `package pipe
type Callback func(int) string
type Alias = Callback
type Other func(x int) string
type Client struct{}
func (Client) Reset() {}
func (*Client) Push(xs ...int) string { return "" }

var Original interface { Push(xs ...int) string; Reset() }
var Reordered interface { Reset(); Push(v ...int) string }
var NotVariadic interface { Push(xs []int) string; Reset() }
var DifferentReturn interface { Push(xs ...int) int; Reset() }
var Local interface { hidden() }
var Function func(n int) string
var LocalWithName interface { Named(int) }
`
const foreign = `package peer
var Hidden interface { hidden() }
var Named interface { Named(x int) }
`

func must(err error) {
	if err != nil {
		panic(err)
	}
}
func compile(path, source string) *types.Package {
	set := token.NewFileSet()
	f, err := parser.ParseFile(set, "sample.go", source, 0)
	must(err)
	pkg, err := new(types.Config).Check(path, set, []*ast.File{f}, nil)
	must(err)
	return pkg
}

func main() {
	p := compile("example.test/pipe", sample)
	q := compile("example.test/other", foreign)
	get := func(s string) types.Type { return p.Scope().Lookup(s).Type() }
	want := get("Original").Underlying().(*types.Interface)
	checks := map[string]bool{
		"alias":              types.Identical(get("Callback"), get("Alias")),
		"nominal":            types.Identical(get("Callback"), get("Other")),
		"nominalAssignable":  types.AssignableTo(get("Callback"), get("Other")),
		"functionAssignable": types.AssignableTo(get("Function"), get("Callback")),
		"functionIdentity":   types.Identical(get("Function"), get("Callback")),
		"underlying":         types.Identical(get("Function"), get("Callback").Underlying()),
		"orderAndLabels":     types.Identical(get("Original"), get("Reordered")),
		"variadic":           types.Identical(get("Original"), get("NotVariadic")),
		"returnType":         types.Identical(get("Original"), get("DifferentReturn")),
		"unexported":         types.Identical(get("Local"), q.Scope().Lookup("Hidden").Type()),
		"exported":           types.Identical(get("LocalWithName"), q.Scope().Lookup("Named").Type()),
		"byValue":            types.Implements(get("Client"), want),
		"byPointer":          types.Implements(types.NewPointer(get("Client")), want),
	}
	// Independent canonical JSON check. In particular, leave <init> intact.
	var keys map[string]struct{ Fragment string }
	data, err := os.ReadFile("evidence/keys.json")
	must(err)
	must(json.Unmarshal(data, &keys))
	for label, expected := range keys {
		src, err := os.ReadFile("examples/" + label + ".kmd.json")
		must(err)
		var obj any
		input := json.NewDecoder(bytes.NewReader(src))
		input.UseNumber()
		must(input.Decode(&obj))
		var compact bytes.Buffer
		enc := json.NewEncoder(&compact)
		enc.SetEscapeHTML(false)
		must(enc.Encode(obj))
		sum := fmt.Sprintf("%x", sha256.Sum256(bytes.TrimSuffix(compact.Bytes(), []byte{'\n'})))
		if sum != expected.Fragment {
			panic("canonical encoding mismatch: " + label)
		}
	}
	must(json.NewEncoder(os.Stdout).Encode(map[string]any{
		"sdk": runtime.Version(), "fragments": len(keys), "checks": checks,
	}))
}
