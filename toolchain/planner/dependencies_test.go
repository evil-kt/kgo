package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"

	"golang.org/x/mod/modfile"
)

func TestDependencyHeaders(t *testing.T) {
	root := t.TempDir()
	write := func(name, source string) {
		file := filepath.Join(root, name)
		if err := os.MkdirAll(filepath.Dir(file), 0755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(file, []byte(source), 0644); err != nil {
			t.Fatal(err)
		}
	}
	const module = `module example.org/demo
go 1.26.0

require example.com/my-lib v1.0.0
replace example.com/my-lib/sub => ../sub
`
	mod, err := modfile.Parse("go.mod", []byte(module), nil)
	if err != nil {
		t.Fatal(err)
	}
	write("go.mod", module)
	write("nested/go.mod", "module unrelated")
	for _, name := range []string{"_ignore.kt", ".hidden.kt", "vendor/p/bad.kt", "node_modules/bad.kt", "nested/z.kt", "testdata/wrong.kt", ".cache/q.kt", "_gen/q.kt"} {
		write(name, "import go.invalid.module.failure")
	}
	write("app/A.kt", "/* comment */package sample.app; import go.example.com.my_lib.Foo as Other\n"+
		"import go.example.com.my_lib.sub.values.*\nval quote = \"\"\"\nimport go.invalid.inner.Foo\n\"\"\"")
	write("app/B.kt", "package sample.app\nimport go.example.com.my_lib.\x60object\x60\n")
	write("app/T_test.kt", "package sample.app\n import go . example . com . my_lib . check . *")
	entry := &projectModule{root: root, path: mod.Module.Mod.Path, mod: mod, main: true}
	if err = entry.index(); err != nil {
		t.Fatal(err)
	}
	c := moduleCatalog{primary: entry, order: []*projectModule{entry}, modules: map[string]*projectModule{entry.path: entry}}
	m := map[string]*dependencyFile{}
	err = c.dependencyHeaders(entry, true, m)
	if err != nil {
		t.Fatal(err)
	}
	if len(m) != 2 {
		t.Fatalf("got %v", m)
	}
	for name, want := range map[string]string{
		"zz_kgo_imports.go":      "package app\nimport _ \"example.com/my-lib\"\nimport _ \"example.com/my-lib/sub/values\"\n",
		"zz_kgo_imports_test.go": "package app\nimport _ \"example.com/my-lib/check\"\n",
	} {
		f := m[filepath.Join(root, "app", name)]
		if f == nil || string(f.content()) != want {
			t.Fatalf("%s: got %#v; want %s", name, f, want)
		}
	}
}
func TestAmbiguousDependency(t *testing.T) {
	mod, err := modfile.Parse("go.mod", []byte("module x\nrequire a.example/test-lib v1.0.0\nrequire a.example/test_lib v1.0.0\n"), nil)
	if err != nil {
		t.Fatal(err)
	}
	if _, err = resolveGoPackage(mod, "a.example.test_lib", ""); err == nil || !strings.Contains(err.Error(), "ambiguous") {
		t.Fatal(err)
	}
}
func TestGoFlagPrecedence(t *testing.T) {
	t.Setenv("GOFLAGS", `-x '-modfile=other dir/a.mod'`)
	for want, args := range map[string][]string{
		"other dir/a.mod": nil, "main.mod": {"-modfile=main.mod"}, "alt.mod": {"--modfile", "alt.mod"},
	} {
		if actual := goFlag(args, "-modfile"); actual != want {
			t.Errorf("got %q, expected %q", actual, want)
		}
	}
}
