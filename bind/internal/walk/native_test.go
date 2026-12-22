package walk_test

import (
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"

	"github.com/evil-kt/kgo/bind/internal/load"
	"github.com/evil-kt/kgo/bind/internal/walk"
)

func TestNativeFacts(t *testing.T) {
	root := t.TempDir()
	for file, src := range map[string]string{
		"go.mod": "module local.test/types\n\ngo 1.26.0\n",
		"api.go": `package api
type No struct{ Visible int; hidden []int }
type Yes struct { X int; Next *Yes }
func (Yes) V() {}
func (*Yes) P() {}
type Outer struct{ Yes }
type Alias = Yes
type Pair [2]int
type Collection []int
func Run(x Yes) (Pair,error) {return Pair{},nil}
`,
	} {
		if err := os.WriteFile(filepath.Join(root, file), []byte(src), 0600); err != nil {
			t.Fatal(err)
		}
	}
	pkgs, err := load.Packages(root, append(os.Environ(), "GOWORK=off", "GOPROXY=off"), ".")
	if err != nil {
		t.Fatal(err)
	}
	info := walk.Native(pkgs[0])
	seen := map[string]bool{}
	for _, typ := range info.Types {
		seen[typ.Name] = true
		if typ.Comparable != (typ.Name == "Yes" || typ.Name == "Outer" || typ.Name == "Pair") {
			t.Errorf("%+v", typ)
		}
		if typ.Name == "Outer" && (!slices.Equal(typ.ValueMethods, []string{"V"}) || !slices.Equal(typ.PointerMethods, []string{"P", "V"})) {
			t.Errorf("promoted methods: %+v", typ)
		}
	}
	if len(seen) != 5 || seen["Alias"] {
		t.Errorf("defined types %v", seen)
	}
	found := map[string]bool{}
	for _, src := range info.Sources {
		found[src.Name] = true
		if !strings.HasSuffix(src.File, "api.go") || src.Line < 2 || src.Column < 1 || src.Signature == "" {
			t.Errorf("%+v", src)
		}
	}
	if !found["No.Visible"] || found["No.hidden"] || !found["Yes.P"] || !found["Run"] || !found["Alias"] {
		t.Fatal(found)
	}
}
