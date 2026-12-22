package main

import (
	"encoding/json"
	"fmt"
	"go/parser"
	"go/token"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
	"unicode"

	"golang.org/x/mod/modfile"
	"golang.org/x/mod/module"
)

// This is also the namespace used by StubTypes.stubKotlinPackage.
func kotlinImportPath(path string) string {
	var out strings.Builder
	start := true
	for _, r := range path {
		if r == '/' || r == '.' {
			out.WriteByte('.')
			start = true
			continue
		}
		if start && unicode.IsDigit(r) {
			out.WriteByte('_')
		}
		if unicode.IsLetter(r) || unicode.IsDigit(r) || r == '_' {
			out.WriteRune(r)
		} else {
			out.WriteByte('_')
			if r > 0xffff {
				out.WriteByte('_')
			}
		}
		start = false
	}
	return out.String()
}

// Bind against declared module paths, retaining dots in a domain name and
// punctuation in the module path. Do not guess a network location from an
// unresolved Kotlin symbol. The Go command owns replacements and MVS.
func resolveGoPackage(mod *modfile.File, name, sdk string) (string, error) {
	path := ""
	best := 0
	var conflict bool
	consider := func(m string) {
		prefix := kotlinImportPath(m)
		if len(prefix) < best || (name != prefix && !strings.HasPrefix(name, prefix+".")) {
			return
		}
		candidate := m + strings.ReplaceAll(name[len(prefix):], ".", "/")
		if len(prefix) == best && path != candidate {
			conflict = true
			return
		}
		if len(prefix) > best {
			conflict = false
		}
		path, best = candidate, len(prefix)
	}
	if mod.Module != nil {
		consider(mod.Module.Mod.Path)
	}
	for _, r := range mod.Require {
		consider(r.Mod.Path)
	}
	for _, r := range mod.Replace {
		consider(r.Old.Path)
	}
	if conflict {
		return "", fmt.Errorf("ambiguous Go package go.%s", name)
	}
	if best == 0 {
		path = strings.ReplaceAll(name, ".", "/")
		if !filepath.IsLocal(path) {
			return "", fmt.Errorf("invalid Go package go.%s", name)
		}
		if s, err := os.Stat(filepath.Join(sdk, "src", path)); err != nil || !s.IsDir() {
			return "", fmt.Errorf("go.%s: no standard package or matching require in go.mod; add the module with go get or declare a replace", name)
		}
	}
	if err := module.CheckImportPath(path); err != nil {
		return "", err
	}
	return path, nil
}

// An import can name the package itself (possibly with an alias).
// Prefer an existing complete SDK path or an exact module over treating
// the last component as a declaration. A wildcard always names a package.
func goReference(mod *modfile.File, ref, sdk string) (string, bool, error) {
	if !strings.HasSuffix(ref, ".*") {
		if path, err := resolveGoPackage(mod, ref, sdk); err == nil {
			for _, r := range mod.Require {
				if r.Mod.Path == path {
					return path, true, nil
				}
			}
			for _, r := range mod.Replace {
				if r.Old.Path == path {
					return path, true, nil
				}
			}
			if st, e := os.Stat(filepath.Join(sdk, "src", path)); e == nil && st.IsDir() {
				return path, true, nil
			}
			if activePlan != nil {
				for _, m := range activePlan.Modules {
					if strings.HasPrefix(path, m.Path+"/") {
						if st, e := os.Stat(filepath.Join(m.Root, filepath.FromSlash(path[len(m.Path)+1:]))); e == nil && st.IsDir() {
							return path, true, nil
						}
					}
				}
			}
		}
	}
	at := strings.LastIndexByte(ref, '.')
	if at <= 0 {
		return "", false, fmt.Errorf("unresolved Go import go.%s", ref)
	}
	p, err := resolveGoPackage(mod, ref[:at], sdk)
	return p, false, err
}

type dependencyFile struct {
	pkg   string
	paths map[string]bool
}

// The module being tidied needs both production and test headers. A
// referenced library needs production declarations only, including for
// pure Kotlin directories that would otherwise be invisible to cmd/go.
func (c *moduleCatalog) dependencyHeaders(m *projectModule, tests bool, deps map[string]*dependencyFile) error {
	names := c.namesFor(m)
	explicitRuntime := false
	for _, r := range m.mod.Require {
		if r.Mod.Path == runtimeModule {
			explicitRuntime = true
		}
	}
	for _, src := range m.files {
		if src.test && !tests {
			continue
		}
		path, h := src.file, src.header
		if src.err != nil {
			return fmt.Errorf("%s: %w", path, src.err)
		}
		pkg := goPackageName(h.pkg)
		if !token.IsIdentifier(pkg) {
			return fmt.Errorf("%s: invalid package %q", path, pkg)
		}
		suffix := ".go"
		if src.test {
			suffix = "_test.go"
		}
		target := filepath.Join(filepath.Dir(path), "zz_kgo_imports"+suffix)
		group := deps[target]
		if group == nil {
			group = &dependencyFile{pkg, map[string]bool{}}
			deps[target] = group
		}
		if group.pkg != pkg {
			return fmt.Errorf("%s: expected package %s", path, group.pkg)
		}
		if explicitRuntime {
			group.paths[runtimeModule] = true
		}
		for _, path := range h.blank {
			group.paths[path] = true
		}
		for _, ref := range h.imports {
			if goName, ok := strings.CutPrefix(ref.path, "go."); ok {
				p, _, e := c.resolveReference(names, goName, ref.qualified)
				if e != nil {
					return fmt.Errorf("%s: %w", path, e)
				}
				group.paths[p] = true
				continue
			}
			dep, p, e := c.imported(m, ref.path)
			if e != nil {
				return fmt.Errorf("%s: %w", path, e)
			}
			// Intra-module Kotlin imports may form legal package cycles.
			// All packages in this module already participate in tidy.
			if dep != nil && dep != m {
				group.paths[p] = true
				if e := includeModule(group.paths, dep); e != nil {
					return e
				}
			}
		}
	}
	return nil
}

// A Kotlin dependency is the entire production module. Ensure that a
// vendor copy includes its other Kotlin packages, even when the native
// entry point names only one of them or the library has package cycles.
// Add the edges to the consumer, never between the library packages.
func includeModule(paths map[string]bool, m *projectModule) error {
	for _, src := range m.files {
		if src.test {
			continue
		}
		rel, e := filepath.Rel(m.root, filepath.Dir(src.file))
		if e != nil {
			return e
		}
		path := m.path
		if rel != "." {
			path += "/" + filepath.ToSlash(rel)
		}
		paths[path] = true
	}
	return nil
}

func (c *moduleCatalog) nativeImports(m *projectModule, tests bool, deps map[string]*dependencyFile) error {
	for _, file := range m.goFiles {
		test := strings.HasSuffix(file, "_test.go")
		if test && !tests {
			continue
		}
		tree, _ := parser.ParseFile(token.NewFileSet(), file, nil, parser.ImportsOnly)
		if tree == nil {
			continue
		}
		for _, imp := range tree.Imports {
			path, e := strconv.Unquote(imp.Path.Value)
			if e != nil {
				continue
			}
			target := c.byPath(path)
			if target == nil || m == target || !target.kotlin(false) {
				continue
			}
			suffix := ".go"
			if test {
				suffix = "_test.go"
			}
			name := filepath.Join(filepath.Dir(file), "zz_kgo_native"+suffix)
			group := deps[name]
			if group == nil {
				group = &dependencyFile{tree.Name.Name, map[string]bool{}}
				deps[name] = group
			}
			if e = includeModule(group.paths, target); e != nil {
				return e
			}
		}
	}
	return nil
}

func (c *moduleCatalog) maintenanceHeaders(workspace bool) (map[string]*dependencyFile, error) {
	deps := map[string]*dependencyFile{}
	roots := map[string]bool{}
	if workspace {
		for _, m := range c.order {
			if m.main {
				roots[m.path] = true
			}
		}
	} else {
		roots[c.primary.path] = true
	}
	p, err := c.plan(roots, true)
	if err != nil {
		return nil, err
	}
	for _, job := range p.Modules {
		m := c.modules[job.Path]
		if err := c.dependencyHeaders(m, roots[m.path], deps); err != nil {
			return nil, err
		}
	}
	if len(p.Modules) > 0 && len(c.order) > 1 {
		for _, m := range c.order {
			if !roots[m.path] && !m.kotlin(false) {
				continue
			}
			if err := c.nativeImports(m, roots[m.path], deps); err != nil {
				return nil, err
			}
		}
	}
	return deps, nil
}

func (d *dependencyFile) content() []byte {
	var paths []string
	for p := range d.paths {
		paths = append(paths, p)
	}
	sort.Strings(paths)
	var b strings.Builder
	b.WriteString("package " + d.pkg + "\n")
	for _, p := range paths {
		b.WriteString("import _ " + strconv.Quote(p) + "\n")
	}
	return []byte(b.String())
}

// Read flags consumed by the Go driver without changing its other options.
// GOFLAGS permits a quoted argument, for instance "-modfile=a b.mod".
func goFlag(arguments []string, name string) string {
	var value string
	rest := strings.TrimSpace(os.Getenv("GOFLAGS"))
	var options []string
	for rest != "" {
		var opt string
		if rest[0] == '\'' || rest[0] == '"' {
			opt, rest, _ = strings.Cut(rest[1:], rest[:1])
		} else if n := strings.IndexAny(rest, " \t\r\n"); n >= 0 {
			opt, rest = rest[:n], rest[n:]
		} else {
			opt, rest = rest, ""
		}
		options = append(options, opt)
		rest = strings.TrimSpace(rest)
	}
	options = append(options, arguments...)
	for i := 0; i < len(options); i++ {
		s := options[i]
		if strings.HasPrefix(s, "--") {
			s = s[1:]
		}
		if v, ok := strings.CutPrefix(s, name+"="); ok {
			value = v
		} else if s == name && i+1 < len(options) {
			i++
			value = options[i]
		}
	}
	return value
}

func moduleMaintenance(tool, sdk string, args []string, raw func() error) error {
	root, err := kotlinRoot()
	if err != nil {
		return err
	}
	if root == "" && args[0] != "work" {
		return raw()
	}
	cwd, err := os.Getwd()
	if err != nil {
		return err
	}
	work, err := activeWorkFile(cwd, root)
	if err != nil {
		return err
	}
	if args[0] == "work" && work == "" {
		return raw()
	}
	path := goFlag(args[2:], "-modfile")
	if path != "" {
		path = absoluteFrom(cwd, path)
	}
	c, err := catalog(sdk, root, path, work, true, "")
	if err != nil {
		return err
	}
	deps, err := c.maintenanceHeaders(args[0] == "work")
	if err != nil {
		return err
	}
	if len(deps) == 0 {
		return raw()
	}
	if goFlag(args[2:], "-overlay") != "" {
		return fmt.Errorf("Kotlin dependency scan cannot safely combine another -overlay")
	}
	dir, err := os.MkdirTemp("", "kgo-deps-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(dir)
	overlay := map[string]string{}
	for name, d := range deps {
		file := filepath.Join(dir, fmt.Sprintf("imports%d", len(overlay)))
		if err = os.WriteFile(file, d.content(), 0600); err != nil {
			return err
		}
		// Never shadow a project file, including a symbolic link.
		for {
			_, e := os.Lstat(name)
			if os.IsNotExist(e) {
				break
			}
			if e != nil {
				return e
			}
			name = filepath.Join(filepath.Dir(name), "z"+filepath.Base(name))
		}
		overlay[name] = file
	}
	encoded, err := json.Marshal(map[string]any{"Replace": overlay})
	if err != nil {
		return err
	}
	index := filepath.Join(dir, "overlay.json")
	if err = os.WriteFile(index, encoded, 0600); err != nil {
		return err
	}
	if os.Getenv("KGO_TRACE") == "1" {
		fmt.Fprintf(os.Stderr, "kgo: %d Kotlin dependency headers for go %s %s\n", len(overlay), args[0], args[1])
	}
	cmd := exec.Command(tool, append([]string{args[0], args[1], "-overlay=" + index}, args[2:]...)...)
	cmd.Stdin, cmd.Stdout, cmd.Stderr = os.Stdin, os.Stdout, os.Stderr
	return cmd.Run()
}
