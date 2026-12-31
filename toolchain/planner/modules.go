package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"go/parser"
	"go/token"
	"io"
	"io/fs"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"sort"
	"strconv"
	"strings"

	"golang.org/x/mod/modfile"
	"golang.org/x/mod/module"
)

// A plan is private to one invocation of the Kotlin launcher. Go remains
// responsible for version selection and resolving module replacements.
type modulePlan struct {
	Inputs              map[string]string `json:",omitempty"`
	Vendor, VendorMount string
	Project             string
	ModFile             string
	Modules             []moduleJob // dependencies before consumers
}
type moduleJob struct {
	Path, Root string
	Group      string `json:",omitempty"` // non-empty for a cyclic component of Kotlin modules
	Mount      string // private overlay destination for a module-cache source
	Tests      bool
	GoImports  map[string]bool // Go import path -> package qualifier requested
	Imports    []string        // other Kotlin modules whose declarations this module needs
}

func (j moduleJob) target() string {
	if j.Mount != "" {
		return j.Mount
	}
	return j.Root
}

type sourceHeader struct {
	file   string
	header fileHeader
	test   bool
	err    error
}
type projectModule struct {
	path, root             string
	mod                    *modfile.File
	main, cached, vendored bool
	projection             map[string]bool
	files                  []sourceHeader
	excluded               []string
	goFiles                []string
}
type moduleCatalog struct {
	maintenance bool
	physical    map[string]string
	modules     map[string]*projectModule
	order       []*projectModule
	vendor      string
	workspace   *modfile.WorkFile
	workFile    string
	project     string
	primary     *projectModule
	modFile     string
	sdk         string
}

func absoluteFrom(base, p string) string {
	if !filepath.IsAbs(p) {
		p = filepath.Join(base, p)
	}
	return filepath.Clean(p)
}

func readModule(dir, path string) (*modfile.File, error) {
	if path == "" {
		path = filepath.Join(dir, "go.mod")
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, err
	}
	mod, err := modfile.Parse(path, data, nil)
	if err == nil && mod.Module == nil {
		return nil, fmt.Errorf("missing module directive in %s", path)
	}
	return mod, err
}

// Respect explicit GOWORK, including off. Do not accidentally use the
// compiler repository's own development workspace for its nested examples.
func activeWorkFile(cwd, root string) (string, error) {
	switch s := os.Getenv("GOWORK"); s {
	case "off":
		return "", nil
	case "", "auto":
		for dir := cwd; ; dir = filepath.Dir(dir) {
			file := filepath.Join(dir, "go.work")
			if info, err := os.Stat(file); err == nil && info.Mode().IsRegular() {
				rt := os.Getenv("KGO_LOCAL_RT")
				if s == "" && rt != "" && dir == filepath.Dir(rt) && root != "" && root != rt && root != filepath.Join(dir, "bind") && root != filepath.Join(dir, "gokt") {
					return "", os.Setenv("GOWORK", "off")
				}
				return file, nil
			} else if err != nil && !os.IsNotExist(err) {
				return "", err
			}
			if dir == filepath.Dir(dir) {
				return "", nil
			}
		}
	default:
		if !filepath.IsAbs(s) {
			return "", fmt.Errorf("GOWORK must be an absolute path")
		}
		return s, nil
	}
}

func (c *moduleCatalog) add(dir, name, modFile string, main, cached bool) (*projectModule, error) {
	dir = filepath.Clean(dir)
	f, e := readModule(dir, modFile)
	if e != nil {
		return nil, e
	}
	if name == "" {
		name = f.Module.Mod.Path
	}
	if old := c.modules[name]; old != nil {
		if old.root != dir {
			return nil, fmt.Errorf("two directories for module %s", name)
		}
		return old, nil
	}
	m := &projectModule{path: name, root: dir, mod: f, main: main, cached: cached}
	if err := m.indexMode(c.maintenance); err != nil {
		return nil, err
	}
	c.physical = nil
	c.modules[m.path] = m
	c.order = append(c.order, m)
	return m, nil
}

// Query only declared module paths, not "all". Walking the full remote
// graph for every build would defeat lazy module loading. -e allows an
// unrelated unavailable requirement to stay unused.
func (c *moduleCatalog) selectedModules(owner *projectModule, paths []string, tests bool) error {
	if len(paths) == 0 {
		return nil
	}
	args := []string{"list", "-m", "-e", "-mod=readonly", "-json"}
	if c.modFile != "" {
		args = append(args, "-modfile="+c.modFile)
	}
	sort.Strings(paths)
	cmd := exec.Command(filepath.Join(c.sdk, "bin", "go"), append(args, paths...)...)
	cmd.Dir = c.project
	cmd.Env = append(os.Environ(), "GOTOOLCHAIN=local", "GOFLAGS=")
	var errors bytes.Buffer
	cmd.Stderr = &errors
	data, err := cmd.Output()
	if err != nil {
		return fmt.Errorf("go list -m: %w: %s", err, strings.TrimSpace(errors.String()))
	}
	decoder := json.NewDecoder(bytes.NewReader(data))
	var missing []listedModule
	for {
		var r listedModule
		if e := decoder.Decode(&r); e == io.EOF {
			break
		} else if e != nil {
			return e
		}
		if r.Path == runtimeModule || c.modules[r.Path] != nil {
			continue
		}
		if r.Dir == "" {
			if r.Version != "" && (r.Replace == nil || r.Replace.Version != "") {
				missing = append(missing, r)
			}
			continue
		}
		if err := c.addSelected(r); err != nil {
			return err
		}
	}
	for _, r := range missing {
		if owner != nil && !c.needsSource(owner, r.Path, tests) {
			continue
		}
		dir, err := c.fetchSource(r)
		if err != nil {
			return err
		}
		r.Dir = dir
		if err = c.addSelected(r); err != nil {
			return err
		}
	}
	return nil
}

type listedModule struct {
	Path, Dir, Version string
	Replace            *struct{ Path, Version string }
}

func (c *moduleCatalog) addSelected(r listedModule) error {
	if r.Dir == "" || !filepath.IsAbs(r.Dir) {
		return fmt.Errorf("missing Go module directory for %s", r.Path)
	}
	// Modules predating go.mod cannot contain Kotlin/Go modules.
	if _, err := os.Stat(filepath.Join(r.Dir, "go.mod")); os.IsNotExist(err) {
		return nil
	}
	_, err := c.add(r.Dir, r.Path, "", false, r.Replace == nil || r.Replace.Version != "")
	return err
}

// A module's Kotlin namespace need not resemble its Go module path.
// Only request source for selected, declared dependencies. Never turn
// arbitrary dotted names into download URLs.
func (c *moduleCatalog) needsSource(m *projectModule, path string, tests bool) bool {
	direct := false
	for _, r := range m.mod.Require {
		if r.Mod.Path == path && !r.Indirect {
			direct = true
		}
	}
	prefix := "go." + kotlinImportPath(path)
	for _, src := range m.files {
		if src.test && !tests {
			continue
		}
		for _, ref := range src.header.imports {
			if strings.HasPrefix(ref.path, "go.") {
				if ref.path == prefix || strings.HasPrefix(ref.path, prefix+".") {
					return true
				}
				continue
			}
			if !direct || strings.HasPrefix(ref.path, "kotlin.") || strings.HasPrefix(ref.path, "gokotlin.") || strings.HasPrefix(ref.path, "kotlinx.coroutines.") {
				continue
			}
			if dep, _, _ := c.imported(m, ref.path); dep == nil {
				return true
			}
		}
	}
	if direct {
		for _, file := range m.goFiles {
			if !tests && strings.HasSuffix(file, "_test.go") {
				continue
			}
			if !c.maintenance {
				if ok, _ := targetContext.MatchFile(filepath.Dir(file), filepath.Base(file)); !ok {
					continue
				}
			}
			tree, _ := parseGo(token.NewFileSet(), file, parser.ImportsOnly)
			if tree == nil {
				continue
			}
			for _, imp := range tree.Imports {
				p, _ := strconv.Unquote(imp.Path.Value)
				if p == path || strings.HasPrefix(p, path+"/") {
					return true
				}
			}
		}
	}
	return false
}

// Download into the Go module cache through cmd/go with its normal
// checksums. The probe cannot edit the project's go.mod or go.sum.
func (c *moduleCatalog) fetchSource(r listedModule) (string, error) {
	path, version := r.Path, r.Version
	if r.Replace != nil {
		path, version = r.Replace.Path, r.Replace.Version
	}
	if err := module.Check(path, version); err != nil {
		return "", err
	}
	tmp, err := os.MkdirTemp("", "kgo-download-")
	if err != nil {
		return "", err
	}
	defer os.RemoveAll(tmp)
	file := c.modFile
	if file == "" {
		file = filepath.Join(c.project, "go.mod")
	}
	b, err := os.ReadFile(file)
	if err != nil {
		return "", err
	}
	target := filepath.Join(tmp, "probe.mod")
	if err = writePrivateModule(target, b, strings.TrimSuffix(file, ".mod")+".sum", filepath.Join(tmp, "probe.sum")); err != nil {
		return "", err
	}
	cmd := exec.Command(filepath.Join(c.sdk, "bin", "go"), "mod", "download", "-json", "-modfile="+target, path+"@"+version)
	cmd.Dir = c.project
	cmd.Env = append(os.Environ(), "GOWORK=off", "GOTOOLCHAIN=local", "GOFLAGS=")
	var stderr bytes.Buffer
	cmd.Stderr = &stderr
	data, err := cmd.Output()
	var info struct{ Dir, Error string }
	if e := json.Unmarshal(data, &info); e != nil && err == nil {
		return "", e
	}
	if err != nil || info.Error != "" || info.Dir == "" {
		return "", fmt.Errorf("Go dependency %s@%s: %s %s", path, version, info.Error, strings.TrimSpace(stderr.String()))
	}
	return info.Dir, nil
}

func catalog(sdk, root, modFile, work string, maintenance bool, mode string) (*moduleCatalog, error) {
	c := &moduleCatalog{maintenance: maintenance, sdk: sdk, modules: map[string]*projectModule{}, project: root, workFile: work, modFile: modFile}
	if work != "" {
		data, err := os.ReadFile(work)
		if err != nil {
			return nil, err
		}
		c.workspace, err = modfile.ParseWork(work, data, nil)
		if err != nil {
			return nil, err
		}
		for _, u := range c.workspace.Use {
			d := absoluteFrom(filepath.Dir(work), u.Path)
			m, e := c.add(d, "", "", true, false)
			if e != nil {
				return nil, e
			}
			if d == root {
				c.primary = m
			}
			if c.project == "" {
				c.project = d
			}
		}
	}
	if root != "" && c.primary == nil && (work == "" || maintenance) {
		m, e := c.add(root, "", modFile, true, false)
		if e != nil {
			return nil, e
		}
		c.primary = m
	}
	if len(c.order) == 0 {
		return c, nil
	}
	if !maintenance {
		enabled, err := c.vendoring(mode)
		if err != nil {
			return nil, err
		}
		if enabled {
			return c, c.vendorModules()
		}
	}
	// Do not inspect the requirements of every workspace sibling.
	// Reachable modules expand their own dependency lists on demand.
	slices.SortFunc(c.order, func(a, b *projectModule) int { return strings.Compare(a.path, b.path) })
	return c, nil
}

// Resolve direct module references only when the owner is selected.
// Go's main-module graph owns replacements, including transitive ones.
func (c *moduleCatalog) expand(m *projectModule, tests bool) error {
	if c.vendor != "" {
		return nil
	}
	var paths []string
	declared := map[string]bool{}
	for _, r := range m.mod.Require {
		name := r.Mod.Path
		if name == runtimeModule || c.modules[name] != nil || !m.main && r.Indirect {
			continue
		}
		declared[name] = true
		paths = append(paths, name)
	}
	if c.maintenance && m.main {
		for _, r := range m.mod.Replace {
			name := r.Old.Path
			if r.Old.Version != "" || r.New.Version != "" || name == runtimeModule || c.modules[name] != nil || declared[name] {
				continue
			}
			d := absoluteFrom(m.root, r.New.Path)
			if _, err := os.Stat(filepath.Join(d, "go.mod")); err == nil {
				if _, err := c.add(d, name, "", false, false); err != nil {
					return err
				}
			}
		}
	}
	return c.selectedModules(m, paths, tests)
}

// Index headers only. In particular, a syntax error in an unreferenced
// workspace member is not a diagnostic in the selected Kotlin module.
func (m *projectModule) index() error { return m.indexMode(false) }

func (m *projectModule) indexMode(maintenance bool) error {
	return sourceWalk(m.root, func(file string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if d.IsDir() {
			if slices.Contains(m.excluded, file) {
				return filepath.SkipDir
			}
			skip, e := skipModuleDir(m.root, file, d)
			if e != nil {
				return e
			}
			if skip {
				return filepath.SkipDir
			}
			return nil
		}
		if ktSource(d) {
			if sourcePath(file) == "" {
				return nil
			}
			b, e := sourceBytes(file)
			if e == nil && !maintenance {
				ok, err := matchKotlin(targetContext, file, b)
				if err != nil {
					e = err
				} else if !ok {
					return nil
				}
			}
			h := fileHeader{}
			if e == nil {
				h, e = readHeader(b)
			}
			m.files = append(m.files, sourceHeader{file, h, strings.HasSuffix(file, "_test.kt"), e})
		} else if d.Type().IsRegular() && strings.HasSuffix(file, ".go") && !strings.HasPrefix(d.Name(), ".") && !strings.HasPrefix(d.Name(), "_") {
			m.goFiles = append(m.goFiles, file)
		}
		return nil
	})
}

func (m *projectModule) kotlin(tests bool) bool {
	for _, src := range m.files {
		if tests || !src.test {
			return true
		}
	}
	return false
}

func (c *moduleCatalog) byPath(p string) *projectModule {
	for {
		if m := c.modules[p]; m != nil {
			return m
		}
		at := strings.LastIndexByte(p, '/')
		if at < 0 {
			return nil
		}
		p = p[:at]
	}
}

func (c *moduleCatalog) imported(owner *projectModule, name string) (*projectModule, string, error) {
	var best *projectModule
	pkg, target := "", ""
	ambiguous := false
	for _, m := range c.order {
		for _, src := range m.files {
			p := src.header.pkg
			if p == "" || src.test || len(p) < len(pkg) || !strings.HasPrefix(name, p+".") {
				continue
			}
			dir := filepath.Dir(src.file)
			rel, err := filepath.Rel(m.root, dir)
			if err != nil {
				return nil, "", err
			}
			path := m.path
			if rel != "." {
				path += "/" + filepath.ToSlash(rel)
			}
			if p == pkg && best != nil && target != path {
				if best == owner {
					continue
				}
				if m != owner {
					ambiguous = true
					continue
				}
			}
			best, pkg, target, ambiguous = m, p, path, false
		}
	}
	if ambiguous {
		return nil, "", fmt.Errorf("Kotlin package %s is exported by multiple modules", pkg)
	}
	return best, target, nil
}

// Project module paths into the go.* namespace without modifying go.mod.
func (c *moduleCatalog) namesFor(m *projectModule) *modfile.File {
	f := *m.mod
	f.Require = slices.Clone(f.Require)
	for _, other := range c.order {
		if other.main && other != m {
			f.Require = append(f.Require, &modfile.Require{Mod: module.Version{Path: other.path}})
		}
	}
	return &f
}

func (c *moduleCatalog) edges(m *projectModule, tests bool) (map[string]bool, error) {
	// true means a Kotlin declaration is required. Go-only edges still
	// arrange for a dependency's trees to be available to the Go driver.
	edges := map[string]bool{}
	goImport := func(path string) {
		if dep := c.byPath(path); dep != nil && dep != m {
			if _, ok := edges[dep.path]; !ok {
				edges[dep.path] = false
			}
		}
	}
	if err := c.expandReferences(m, tests); err != nil {
		return nil, err
	}
	m.projection = map[string]bool{}
	names := c.namesFor(m)
	for _, src := range m.files {
		if src.test && !tests {
			continue
		}
		if src.err != nil {
			return nil, fmt.Errorf("%s: %w", src.file, src.err)
		}
		for _, path := range src.header.blank {
			goImport(path)
		}
		for _, ref := range src.header.imports {
			if rest, ok := strings.CutPrefix(ref.path, "go."); ok {
				p, q, e := c.resolveReference(names, rest, ref.qualified)
				if e != nil {
					return nil, fmt.Errorf("%s: %w", src.file, e)
				}
				m.projection[p] = m.projection[p] || q
				goImport(p)
				continue
			}
			dep, _, e := c.imported(m, ref.path)
			if e != nil {
				return nil, fmt.Errorf("%s: %w", src.file, e)
			}
			if dep != nil && dep != m {
				edges[dep.path] = true
			}
		}
	}
	if len(c.order) > 1 {
		for _, file := range m.goFiles {
			if !tests && strings.HasSuffix(file, "_test.go") {
				continue
			}
			if ok, _ := targetContext.MatchFile(filepath.Dir(file), filepath.Base(file)); !c.maintenance && !ok {
				continue
			}
			tree, _ := parseGo(token.NewFileSet(), file, parser.ImportsOnly)
			if tree == nil {
				continue
			}
			for _, imp := range tree.Imports {
				if name, e := strconv.Unquote(imp.Path.Value); e == nil {
					goImport(name)
				}
			}
		}
	}
	return edges, nil
}

func within(root, dir string) bool {
	rel, err := filepath.Rel(root, dir)
	return err == nil && filepath.IsLocal(rel)
}

// A named package can select a direct dependency even when no Go
// source in the main module imports it (for example go test lib/...).
func (c *moduleCatalog) namedTarget(path string) (*projectModule, error) {
	selected := c.byPath(path)
	if c.vendor != "" || selected != nil && selected.main {
		return selected, nil
	}
	var best string
	for _, m := range c.order {
		if !m.main {
			continue
		}
		for _, r := range m.mod.Require {
			id := r.Mod.Path
			if id != runtimeModule && (path == id || strings.HasPrefix(path, id+"/")) && len(id) > len(best) {
				best = id
			}
		}
	}
	if best != "" && c.modules[best] == nil {
		if err := c.selectedModules(nil, []string{best}, false); err != nil {
			return nil, err
		}
	}
	return c.byPath(path), nil
}

func (c *moduleCatalog) targets(cwd string, args []string) (map[string]bool, error) {
	roots := map[string]bool{}
	// Module boundaries, not package reachability, define K2 compilation.
	// A workspace command may name several member directories.
	for i := 1; i < len(args); i++ {
		a := args[i]
		if a == "--" || a == "-args" {
			break
		}
		if strings.HasPrefix(a, "-") {
			if consumesArgument(a) {
				i++
			}
			continue
		}
		if a == "all" {
			for _, m := range c.order {
				if m.main {
					roots[m.path] = true
				}
			}
		} else if strings.HasPrefix(a, ".") || filepath.IsAbs(a) {
			dir := absoluteFrom(cwd, strings.TrimSuffix(a, "..."))
			var found *projectModule
			for _, m := range c.order {
				if !m.main {
					continue
				}
				if within(m.root, dir) && (found == nil || len(m.root) > len(found.root)) {
					found = m
				}
			}
			if found != nil {
				roots[found.path] = true
			} else if strings.HasSuffix(a, "...") && c.workspace != nil {
				for _, m := range c.order {
					if m.main && within(dir, m.root) {
						roots[m.path] = true
					}
				}
			}
		} else if m, err := c.namedTarget(strings.TrimSuffix(a, "/...")); err != nil {
			return nil, err
		} else if m != nil {
			roots[m.path] = true
		}
		if args[0] == "run" {
			break
		}
	}
	if len(roots) == 0 && c.primary != nil {
		roots[c.primary.path] = true
	}
	return roots, nil
}

func (c *moduleCatalog) plan(roots map[string]bool, tests bool) (modulePlan, error) {
	plan := modulePlan{Project: c.project, ModFile: c.modFile, Vendor: c.vendor}
	// Tarjan emits dependency components first. A back edge is not yet a
	// Go package cycle: Kotlin lowering can introduce or remove such edges.
	index, low := map[string]int{}, map[string]int{}
	stacked := map[string]bool{}
	jobs := map[string]moduleJob{}
	var stack []string
	var visit func(*projectModule) error
	visit = func(m *projectModule) error {
		if index[m.path] != 0 {
			return nil
		}
		n := len(index) + 1
		index[m.path], low[m.path] = n, n
		stack = append(stack, m.path)
		stacked[m.path] = true
		job := moduleJob{Path: m.path, Root: m.root, Tests: tests && roots[m.path]}
		if err := c.expand(m, job.Tests); err != nil {
			return err
		}
		edges, err := c.edges(m, job.Tests)
		if err != nil {
			return err
		}
		var names []string
		for name := range edges {
			names = append(names, name)
		}
		sort.Strings(names)
		for _, dep := range names {
			if index[dep] == 0 {
				if err := visit(c.modules[dep]); err != nil {
					return err
				}
				low[m.path] = min(low[m.path], low[dep])
			} else if stacked[dep] {
				low[m.path] = min(low[m.path], index[dep])
			}
			if edges[dep] {
				job.Imports = append(job.Imports, dep)
			}
		}
		if m.kotlin(job.Tests) {
			job.GoImports = m.projection
			jobs[m.path] = job
		}
		if low[m.path] == n {
			var component []string
			for {
				id := stack[len(stack)-1]
				stack = stack[:len(stack)-1]
				stacked[id] = false
				if _, ok := jobs[id]; ok {
					component = append(component, id)
				}
				if id == m.path {
					break
				}
			}
			sort.Strings(component)
			for _, id := range component {
				member := jobs[id]
				if len(component) > 1 {
					member.Group = component[0]
				}
				plan.Modules = append(plan.Modules, member)
			}
		}
		return nil
	}
	for _, m := range c.order {
		if roots[m.path] {
			if err := visit(m); err != nil {
				return plan, err
			}
		}
	}
	return plan, nil
}
