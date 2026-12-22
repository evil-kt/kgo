package main

import (
	"go/ast"
	"go/parser"
	"go/token"
	"go/types"
	"strings"
	"testing"
)

func TestCollapsedEmbeddedFieldNames(t *testing.T) {
	for _, generated := range []bool{false, true} {
		fs := token.NewFileSet()
		u := &kotlinUnit{path: "sample.org/left", symbols: map[string]string{}}
		var files []*ast.File
		for file, src := range map[string]string{
			"base.go": `package left
                type Base struct{ N int }
                type Generic[T any] struct{ Value T }
                type Plain struct{ Base int }`,
			"derived.go": `package left
                type Child struct{ Base }
                type Ptr struct{ *Base }
                type Param struct{ Generic[int] }
                func use() int {
                    sealed:=Child{ Base:Base{ N:1 } }
                    p:=Ptr{Base:&sealed.Base}
                    g:=Param{ Generic:Generic[int]{ Value: 3 } }
                    other:=Plain{Base:4}
                    return p.Base.N+g.Generic.Value+other.Base
                }`,
		} {
			tree, err := parser.ParseFile(fs, file, src, 0)
			if err != nil {
				t.Fatal(err)
			}
			if generated {
				bindGenerated(fs, tree)
			}
			files = append(files, tree)
			u.files = append(u.files, &mixFile{name: file, tree: tree, fromKT: generated})
			for name := range tree.Scope.Objects {
				u.symbols[name] = "Kgo0_" + name
			}
		}
		embedded := embeddedNames(fs, u)
		for _, f := range files {
			renameGlobals(u, f, embedded)
		}
		conf := types.Config{}
		if _, err := conf.Check("sample.org/merged", fs, files, nil); err != nil {
			t.Fatalf("generated=%v: %v", generated, err)
		}
	}
}

func TestReservedMetadataNames(t *testing.T) {
	src := `package sample
        const __kgoSource0 = 0
        var __kgoSource1, unused int
        type __kgoSource2 struct{ __kgoField string }
        func __kgoSource3() { var __kgoLocal int; _ = __kgoLocal }
        func (v __kgoSource2) __kgoMethod() {}`
	file, err := parser.ParseFile(token.NewFileSet(), "sample.go", src, parser.SkipObjectResolution)
	if err != nil {
		t.Fatal(err)
	}
	var b strings.Builder
	reserveInternalNames(&b, file)
	expected := "// kgo-reserve __kgoSource0\n// kgo-reserve __kgoSource1\n// kgo-reserve __kgoSource2\n// kgo-reserve __kgoSource3\n"
	if b.String() != expected {
		t.Fatal(b.String())
	}
}
