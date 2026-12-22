package main

import (
	"go/ast"
	"go/parser"
	"go/token"
	"strings"
	"testing"
)

func TestNativeSliceSignatures(t *testing.T) {
	u := &kotlinUnit{bound: map[string]bool{"Row": true}}
	for source, want := range map[string]string{
		"[]byte":              "kotlin.go.GoSlice<UByte>",
		"[][]string":          "kotlin.go.GoSlice<kotlin.go.GoSlice<String>>",
		"[]Row":               "kotlin.go.GoSlice<Row>",
		"[]*Row":              "kotlin.go.GoSlice<kotlin.Ptr<Row>?>",
		"*[]string":           "kotlin.Ptr<kotlin.go.GoSlice<String>>?",
		"map[string][]string": "kotlin.go.GoMap<String, kotlin.go.GoSlice<String>>",
		"[]int32":             "kotlin.go.GoSlice<kotlin.go.GoInt32>",
		"[]uint32":            "kotlin.go.GoSlice<kotlin.go.GoUInt32>",
		"[]uintptr":           "kotlin.go.GoSlice<kotlin.go.GoUintptr>",
		"[4]byte":             "",
		"[][3]int":            "",
	} {
		e, err := parser.ParseExpr(source)
		if err != nil {
			t.Fatal(err)
		}
		item := nativeShape(u, e)
		if item.kotlin != want || item.input != "" || item.output != "" {
			t.Errorf("%s: got %#v, want %q without conversion", source, item, want)
		}
	}
}

func TestNativeSliceOverloads(t *testing.T) {
	src := `package demo
func edit(b []byte) ([]byte, error)
func echo(s []string) []string
func join(v ...string) string`
	file, err := parser.ParseFile(token.NewFileSet(), "demo.go", src, 0)
	if err != nil {
		t.Fatal(err)
	}
	var stubs strings.Builder
	for _, d := range file.Decls {
		stubs.WriteString(kotlinSignature(d.(*ast.FuncDecl), &kotlinUnit{path: "demo"}, ""))
	}
	text := stubs.String()
	for pattern, want := range map[string]int{
		"arg0: ByteArray": 1, "arg0: kotlin.go.GoSlice<UByte>": 1,
		"Pair<kotlin.go.GoSlice<UByte>, kotlin.GoError?>": 2,
		"arg0: Array<String>":                             1, "arg0: kotlin.go.GoSlice<String>": 1,
		"vararg arg0: String": 1,
	} {
		if strings.Count(text, pattern) != want {
			t.Errorf("expected %d instances of %q in %s", want, pattern, text)
		}
	}
}
