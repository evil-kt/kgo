package walk_test

import (
	"os"
	"path/filepath"
	"testing"

	"github.com/evil-kt/kgo/bind/internal/load"
	"github.com/evil-kt/kgo/bind/internal/walk"
)

func TestAllocationFactsIgnoreCommentsAndPreserveLockBoundaries(t *testing.T) {
	dir := t.TempDir()
	for name, text := range map[string]string{
		"go.mod": "module sample.test/contracts\n\ngo 1.26.0\n",
		"model.go": `package contracts
import "sync"
type Row struct{ Value string }
type Owner struct{ hidden [2]sync.Mutex }
type Wrapper struct{ owner Owner }
type Handle struct{ mu *sync.Mutex }
type noCopy struct{}
func (*noCopy) Lock(){}
func (*noCopy) Unlock(){}
type Marker struct{ _ noCopy }
func Find() *Row { return nil }
// New may be nil according to stale documentation.
func New() *Row { return &Row{} }
func Branch(k bool) *Row { if k {return new(Row)}; return nil }
func Alias(p *Row) *Row { return p }
func NewRow() *Row { return new(Row) }
func Factory() func() { return func(){} }
func Poll() chan string { return nil }
func Events() chan string { return make(chan string) }
func Shadow(new func(int)*Row) *Row {return new(1)}
`,
	} {
		if err := os.WriteFile(filepath.Join(dir, name), []byte(text), 0600); err != nil {
			t.Fatal(err)
		}
	}
	pkgs, err := load.Packages(dir, os.Environ(), ".")
	if err != nil {
		t.Fatal(err)
	}
	api := walk.Native(pkgs[0])
	known := map[string]bool{}
	for _, s := range api.Sources {
		known[s.Name] = s.NonNil
	}
	for _, name := range []string{"Find", "Branch", "Alias", "Poll", "Shadow", "New", "NewRow", "Factory", "Events"} {
		want := name == "New" || name == "NewRow" || name == "Factory" || name == "Events"
		if got, ok := known[name]; !ok || got != want {
			t.Errorf("%s nonNil %v want %v", name, got, want)
		}
	}
	locks := map[string]bool{}
	for _, kind := range api.Types {
		locks[kind.Name] = kind.NoCopy
	}
	for _, name := range []string{"Owner", "Wrapper", "Handle", "Marker"} {
		if got, ok := locks[name]; !ok || got != (name != "Handle") {
			t.Errorf("bad lock metadata for %s: %v", name, locks)
		}
	}
}
