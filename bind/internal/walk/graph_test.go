package walk_test

import (
	"bytes"
	"encoding/json"
	"os"
	"path/filepath"
	"slices"
	"testing"

	"github.com/evil-kt/kgo/bind/internal/load"
	"github.com/evil-kt/kgo/bind/internal/model"
	"github.com/evil-kt/kgo/bind/internal/walk"
)

func TestSignatureGraph(t *testing.T) {
	root := t.TempDir()
	sources := map[string]string{
		"go.mod": "module shapes.test/graph\n\ngo 1.26.0\n",
		"leaf/types.go": `package original
type Key = int32
type Row struct { Next *Row; Data []string }
type Named map[string]*Row
type Alias = Named
type Unused struct{ Token string }
var Unrelated int
func NotRequested() int {return 7}
type NamedFn func(int) (int,error)
type Reader interface{ Read(n int32) string }
`,
		"other/api.go": `package other
type Concrete struct{}
func (*Concrete) Read(n int32) string {return ""}
func (Concrete) Len() int {return 0}
type Embedded struct{Concrete}
type Wrong struct{}
func (Wrong) Read(int) string{return ""}
type AliasInt int32
type NotAnAlias struct{}
func (NotAnAlias) Read(AliasInt) string{return ""}
`,
		"api/api.go": `package api
import "shapes.test/graph/leaf"
type Index = original.Alias
func Items() Index {return nil}
func Run(f original.NamedFn){}
func One(r interface{Read(x original.Key)string; Len() int}){}
func Two(r interface{Len() int; Read(count int32) string}){}
func Three(r interface{original.Reader; Len() int}){}
func Read(r original.Reader){}
func Spread(r interface{Push(...string)}){}
func Slice(r interface{Push([]string)}){}
func Private(r interface{run()}){}
func Open[T any](r interface{Open(T)}){}
func Any(r any){}
`,
	}
	for path, s := range sources {
		file := filepath.Join(root, path)
		if err := os.MkdirAll(filepath.Dir(file), 0755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(file, []byte(s), 0644); err != nil {
			t.Fatal(err)
		}
	}
	pkgs, err := load.Packages(root, append(os.Environ(), "GOWORK=off", "GOPROXY=off"), "./other", "./api")
	if err != nil {
		t.Fatal(err)
	}
	models := walk.NativePackages(pkgs)
	if len(models) != 2 {
		t.Fatal("wanted two explicit packages")
	}
	api, other := models[0], models[1]
	all := map[string]*model.Package{}
	for _, m := range models {
		for _, dep := range m.Native.Dependencies {
			if all[dep.Path] != nil || len(dep.Values)+len(dep.Funcs) > 0 {
				t.Fatal("duplicate or unrelated package API", dep.Path)
			}
			all[dep.Path] = dep
		}
	}
	leaf := all["shapes.test/graph/leaf"]
	if leaf == nil || leaf.Name != "original" {
		t.Fatal("package clause or transitive declaration lost")
	}
	names := []string{}
	for _, d := range leaf.Types {
		names = append(names, d.Name)
	}
	if !slices.Equal(names, []string{"Alias", "Key", "Named", "NamedFn", "Reader", "Row"}) {
		t.Fatalf("type closure %v", names)
	}
	if len(leaf.Native.Sources) == 0 {
		t.Fatal("foreign types have no source location")
	}
	ids := map[string]string{}
	for _, fn := range api.Funcs {
		if len(fn.Params) > 0 {
			ids[fn.Name] = fn.Params[0].Type.Projection
		}
	}
	if ids["One"] == "" || ids["One"] != ids["Two"] || ids["One"] != ids["Three"] || ids["Spread"] == "" || ids["Spread"] == ids["Slice"] {
		t.Fatal("name, ordering, embedding, aliases or variadic identity", ids)
	}
	if ids["Private"] != "" || ids["Any"] != "" || ids["Open"] != "" {
		t.Fatal("unsupported surface became an empty contract", ids)
	}
	for _, decl := range other.Types {
		for _, iface := range []string{"@interfaces." + ids["One"], "shapes.test/graph/leaf.Reader"} {
			var found *model.Implements
			for i := range decl.Implements {
				if decl.Implements[i].Iface == iface {
					found = &decl.Implements[i]
				}
			}
			expected := decl.Name == "Concrete" || decl.Name == "Embedded"
			if expected != (found != nil) || found != nil && !found.ViaPointer {
				t.Fatalf("%s, %s: %+v", decl.Name, iface, found)
			}
		}
	}
	again := walk.NativePackages(pkgs)
	a, _ := json.Marshal(models)
	b, _ := json.Marshal(again)
	if !bytes.Equal(a, b) {
		t.Fatal("nondeterministic projection")
	}
	portable := walk.Package(pkgs[0])
	if portable.Native != nil {
		t.Fatal("native data in portable model")
	}
	for _, fn := range portable.Funcs {
		for _, p := range fn.Params {
			if p.Type.Projection != "" {
				t.Fatal("native projection in portable model")
			}
		}
	}
}
