package walk

import (
	"go/ast"
	"go/parser"
	"go/token"
	"go/types"
	"reflect"
	"testing"
)

func TestConstraintTerms(t *testing.T) {
	files := token.NewFileSet()
	file, err := parser.ParseFile(files, "input.go", `package input
type MyInt int
type Integer interface { ~int | int32 }
type Number interface { Integer | float64 }
type Raw = []byte
type Nested interface { Number | string | Raw }
type Key interface { Nested; comparable }
type Exact interface { Number; int | bool }
type Narrow interface { Number; MyInt | int32 }
type Closed interface { int; string }
type Extra interface { ~int; M() }
type Union interface { Integer | Number }
type Open interface { comparable }
type Values interface { ~[]byte | ~map[string]int }
type Named interface { MyInt; ~int }
`, 0)
	if err != nil {
		t.Fatal(err)
	}
	pkg, err := new(types.Config).Check("input", files, []*ast.File{file}, nil)
	if err != nil {
		t.Fatal(err)
	}
	w := walker{pkg: pkg}
	for name, want := range map[string][]string{
		"Nested": {"~int", "int32", "float64", "string", "[]byte"},
		"Key":    {"~int", "int32", "float64", "string"},
		"Exact":  {"int"},
		"Narrow": {"int32", "MyInt"},
		"Closed": {},
		"Extra":  {},
		"Union":  {"~int", "int32", "float64"},
		"Open":   nil,
		"Values": {"~[]byte", "~map"},
		"Named":  {"MyInt"},
	} {
		terms := w.constraintTerms(pkg.Scope().Lookup(name).Type())
		var got []string
		if terms != nil {
			got = []string{}
			for _, term := range *terms {
				key := term.Type.Name
				if term.Type.Kind == "slice" {
					key = "[]" + term.Type.Elem.Name
				}
				if term.Type.Kind == "map" {
					key = "map"
				}
				if term.Tilde {
					key = "~" + key
				}
				got = append(got, key)
			}
		}
		if !reflect.DeepEqual(got, want) {
			t.Errorf("%s got %#v want %#v", name, got, want)
		}
	}
}
